package iceface.server;

import IceFace.Detector;
import IceFace.InvalidImage;
import IceFace.Mode;
import IceFace.Result;
import com.zeroc.Ice.ConnectionInfo;
import com.zeroc.Ice.Current;
import com.zeroc.Ice.IPConnectionInfo;
import org.opencv.core.Mat;
import org.opencv.core.MatOfByte;
import org.opencv.core.MatOfRect;
import org.opencv.core.Rect;
import org.opencv.core.Scalar;
import org.opencv.core.Size;
import org.opencv.imgcodecs.Imgcodecs;
import org.opencv.imgproc.Imgproc;
import org.opencv.objdetect.CascadeClassifier;

public class DetectorI implements Detector {

    private final CascadeClassifier classifier; // OpenCV detector that finds faces using a trained model.

    /**
     * Loads the Haar Cascade model used to detect frontal faces.
     * Stops the server startup if the model cannot be loaded.
     */
    public DetectorI() {
        classifier = new CascadeClassifier("haarcascade_frontalface_default.xml");

        if (classifier.empty()) {
            throw new IllegalStateException(
                "No se encontró el modelo de rostros."
            );
        }
    }

    /**
     * Processes an image using the requested mode and returns
     * the resulting images, face count and processing time.
     */
    @Override
    public synchronized Result process(byte[] data, Mode mode, Current current)
            throws InvalidImage {
        System.out.printf(
            "[INFO] Solicitud recibida: IP %s, modo %s, imagen de %d bytes.%n",
            clientAddress(current), mode, data == null ? 0 : data.length
        );

        long startTime = System.nanoTime();
        Mat image;

        try {
            image = ImageValidator.readValidatedImage(data);
        } catch (InvalidImage error) {
            System.err.printf("[WARN] Solicitud rechazada: %s%n", error.message);
            throw error;
        }

        try {
            Rect[] faces = detectFaces(image); // Position and size of each detected face.
            byte[][] images = applyMode(image, faces, mode); // Each byte array contains one JPEG image.

            long elapsedTime = System.nanoTime() - startTime;
            int timeMs = (int) (elapsedTime / 1_000_000);

            Result result = new Result(images, faces.length, timeMs);
            System.out.printf(
                "[INFO] Procesamiento completado: %d rostros en %d ms.%n",
                faces.length, timeMs
            );
            return result;
        } finally {
            image.release();
        }
    }

    /**
     * Gets the remote IP from Ice when connection information is available.
     */
    private String clientAddress(Current current) {
        if (current == null || current.con == null) {
            return "desconocida";
        }

        try {
            for (ConnectionInfo info = current.con.getInfo(); info != null; info = info.underlying) {
                if (info instanceof IPConnectionInfo ipInfo
                        && ipInfo.remoteAddress != null && !ipInfo.remoteAddress.isEmpty()) {
                    return ipInfo.remoteAddress;
                }
            }
        } catch (RuntimeException error) {
            return "desconocida";
        }

        return "desconocida";
    }

    /**
     * Converts the image to grayscale, improves its contrast
     * and uses the classifier to locate faces.
     */
    private Rect[] detectFaces(Mat image) {
        Mat grayscaleImage = new Mat(); // OpenCV matrix used to store image pixels.
        MatOfRect detectedFaces = new MatOfRect(); // Rectangles representing detected faces.

        try {
            // Imgproc provides OpenCV's image processing operations.
            Imgproc.cvtColor(image, grayscaleImage, Imgproc.COLOR_BGR2GRAY); // Converts the image to grayscale.
            Imgproc.equalizeHist(grayscaleImage, grayscaleImage); // Improves image contrast.

            // Detect faces using OpenCV's default detection parameters.
            classifier.detectMultiScale(grayscaleImage, detectedFaces);

            Rect[] faces = detectedFaces.toArray();
            return faces;
        } finally {
            grayscaleImage.release();
            detectedFaces.release();
        }
    }

    /**
     * Applies the requested operation to the detected faces.
     * Returns the complete processed image or one individual
     * image per face when extraction mode is selected.
     */
    private byte[][] applyMode(Mat image, Rect[] faces, Mode mode) {
        // Return one complete image, or one image per face when extracting.
        int outputCount = 1;
        if (mode == Mode.extract) {
            outputCount = faces.length;
        }
        byte[][] images = new byte[outputCount][];

        // Process each detected face using its position in the original image.
        for (int index = 0; index < faces.length; index++) {
            Rect face = faces[index];

            // Detection only draws a rectangle over the face.
            // No separate face region is needed for this operation.
            if (mode == Mode.detect) {
                Scalar color = new Scalar(90, 245, 30); // Green rectangle in BGR format.
                int thickness = Math.max(2, image.cols() / 400); // Keeps the rectangle visible in larger images.

                Imgproc.rectangle(image, face, color, thickness);
                continue;
            }

            // Select only the pixels inside the face rectangle without copying them.
            // Modifying these pixels also modifies the corresponding face in the original image.
            Mat faceRegion = image.submat(face);

            try {
                // Blur and pixelation modify the original face region.
                // Extraction returns only that region as a separate JPEG.
                switch (mode) {
                    case blur -> blurFace(faceRegion);
                    case pixelate -> pixelateFace(faceRegion);
                    case extract -> images[index] = encodeImage(faceRegion);
                }
            } finally {
                faceRegion.release();
            }
        }

        // Encode the complete image after processing all faces,
        // unless the individual face images have already been extracted.
        if (mode != Mode.extract) {
            images[0] = encodeImage(image);
        }
        return images;
    }

    /**
     * Blurs a face by replacing each pixel color with a weighted
     * average of nearby pixel colors. This makes edges less sharp
     * and facial details harder to distinguish.
     */
    private void blurFace(Mat faceRegion) {
        // Sigma controls how far the surrounding pixels influence the blur.
        // Use one tenth of the face width so larger faces receive stronger blur.
        double sigma = faceRegion.cols() / 10.0;

        // OpenCV calculates the filter size automatically when Size is (0, 0).
        // Apply the blur directly to the original face region.
        Imgproc.GaussianBlur(
            faceRegion, faceRegion, new Size(0, 0), sigma
        );
    }

    /**
     * Pixelates a face by reducing its resolution and then
     * enlarging it back to its original size, creating visible
     * square blocks instead of fine facial details.
     */
    private void pixelateFace(Mat faceRegion) {
        Mat pixelGrid = new Mat();

        try {
            // OpenCV has no default grid size for pixelation.
            // We use a 10 x 10 grid to reduce the face to 100 pixels.
            Imgproc.resize(
                faceRegion, pixelGrid, new Size(10, 10), 0, 0, Imgproc.INTER_AREA
            );

            // Restore the original face size by repeating pixels instead of
            // smoothing them, creating visible square blocks directly on the face.
            Imgproc.resize(
                pixelGrid, faceRegion, faceRegion.size(), 0, 0,
                Imgproc.INTER_NEAREST
            );
        } finally {
            pixelGrid.release();
        }
    }

    /**
     * Converts an OpenCV image into JPEG bytes so it can
     * be returned to the remote client through Ice.
     */
    private byte[] encodeImage(Mat image) {
        MatOfByte buffer = new MatOfByte();

        try {
            boolean encoded = Imgcodecs.imencode(".jpg", image, buffer);

            if (!encoded || buffer.empty()) {
                throw new IllegalStateException(
                    "No se pudo generar la imagen JPEG."
                );
            }

            byte[] imageBytes = buffer.toArray();
            return imageBytes;
        } finally {
            buffer.release();
        }
    }
}

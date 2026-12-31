package iceface.server;

import IceFace.InvalidImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.opencv.core.Mat;
import org.opencv.core.MatOfByte;
import org.opencv.imgcodecs.Imgcodecs;

public class ImageValidator {

    // Maximum file size and number of pixels allowed per image.
    private static final int MAX_IMAGE_BYTES = 10 * 1024 * 1024;
    private static final long MAX_IMAGE_PIXELS = 16_000_000;

    private static final String INVALID_IMAGE_MESSAGE =
        "No se pudo leer la imagen. Usa un JPG o PNG válido.";

    /**
     * Verifies that the image is a readable JPEG or PNG, has a
     * maximum size of 10 MiB and contains no more than 16 million
     * pixels. Returns an OpenCV matrix ready for processing.
     */
    public static Mat readValidatedImage(byte[] data) throws InvalidImage {
        if (data.length == 0 || data.length > MAX_IMAGE_BYTES) {
            throw new InvalidImage("Selecciona una imagen de hasta 10 MB.");
        }

        validateImageData(data);

        Mat image = decodeImage(data);
        return image;
    }

    /**
     * Uses Java's image reader to identify the actual file format
     * and check the image dimensions before decoding it with OpenCV.
     */
    private static void validateImageData(byte[] data) throws InvalidImage {
        ByteArrayInputStream bytes = new ByteArrayInputStream(data);

        // Allows image readers to access and revisit bytes in memory without creating temporary files.
        try (MemoryCacheImageInputStream input = new MemoryCacheImageInputStream(bytes)) {

            // ImageIO finds readers that recognize the format of the received image.
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);

            if (!readers.hasNext()) {
                throw new InvalidImage(INVALID_IMAGE_MESSAGE);
            }

            ImageReader reader = readers.next(); // Select the first compatible reader.

            try {
                String format = reader.getFormatName();

                // Read the image sequentially and ignore unnecessary metadata.
                reader.setInput(input, true, true);

                if (format.equalsIgnoreCase("JPEG")) {
                    validateJpeg(reader);
                } else if (format.equalsIgnoreCase("PNG")) {
                    // Get the dimensions of the first image in the file (index 0).
                    int width = reader.getWidth(0);
                    int height = reader.getHeight(0);

                    validateDimensions(width, height);
                } else {
                    throw new InvalidImage(INVALID_IMAGE_MESSAGE);
                }
            } finally {
                reader.dispose();
            }
        } catch (IOException error) {
            throw new InvalidImage(INVALID_IMAGE_MESSAGE);
        }
    }

    /**
     * Checks that the image has valid dimensions and does not
     * exceed the pixel limit, preventing excessive memory usage.
     */
    private static void validateDimensions(int width, int height)
            throws InvalidImage {
        long pixels = (long) width * height; // Uses long to avoid overflow when multiplying large dimensions.

        if (width <= 0 || height <= 0 || pixels > MAX_IMAGE_PIXELS) {
            throw new InvalidImage(
                "Imagen dañada o demasiado grande (máximo 16 megapíxeles)."
            );
        }
    }

    /**
     * Checks the dimensions and integrity of a JPEG image.
     * Rejects damaged images that Java may still be able to read.
     */
    private static void validateJpeg(ImageReader reader)
            throws IOException, InvalidImage {
        List<String> warnings = new ArrayList<>();

        // Store warnings reported by Java while reading the JPEG image.
        reader.addIIOReadWarningListener(
            (source, warning) -> warnings.add(warning)
        );

        int width = reader.getWidth(0);
        int height = reader.getHeight(0);

        validateDimensions(width, height);

        // Read the pixels of the first image (0) using default reading parameters (null).
        // This detects damage that cannot be identified by checking dimensions alone.
        reader.readRaster(0, null);

        if (!warnings.isEmpty()) {
            throw new InvalidImage(INVALID_IMAGE_MESSAGE);
        }
    }

    /**
     * Converts the compressed JPEG or PNG bytes into a matrix
     * containing the image pixels, allowing OpenCV to process
     * them. Rejects the image if decoding fails or the resulting
     * dimensions exceed the pixel limit.
     */
    private static Mat decodeImage(byte[] data) throws InvalidImage {
        MatOfByte buffer = new MatOfByte(data); // OpenCV matrix containing the compressed image bytes.
        Mat image;

        try {
            // Decode the compressed bytes to obtain the image's individual color pixels.
            image = Imgcodecs.imdecode(buffer, Imgcodecs.IMREAD_COLOR);
        } finally {
            // The compressed data is no longer needed after decoding.
            buffer.release();
        }

        try {
            // An empty matrix means OpenCV could not obtain the image pixels.
            if (image.empty()) {
                throw new InvalidImage(INVALID_IMAGE_MESSAGE);
            }

            // Verify the actual dimensions of the decoded image.
            validateDimensions(image.cols(), image.rows());
            return image;
        } catch (InvalidImage error) {
            // Release the decoded image if it fails validation.
            image.release();
            throw error;
        }
    }
}

// Shared contract for the HTTP bridge and the image processing server.
module IceFace {
    sequence<byte> Image;
    sequence<Image> Images;
    enum Mode { detect, blur, pixelate, extract }

    // JPEG outputs, detection count, and server processing time in milliseconds.
    struct Result {
        Images images;
        int faceCount;
        int timeMs;
    }

    exception InvalidImage { string message; }

    interface Detector {
        // Process one JPEG or PNG in the requested mode.
        Result process(Image data, Mode mode) throws InvalidImage;
    }
}

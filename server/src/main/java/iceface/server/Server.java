package iceface.server;

import com.zeroc.Ice.Communicator;
import com.zeroc.Ice.Identity;
import com.zeroc.Ice.ObjectAdapter;
import org.opencv.core.Core;

public class Server {

    /**
     * Reads the network configuration and starts the server.
     */
    public static void main(String[] args) {
        String endpoint = readEndpoint();
        startServer(endpoint);
    }

    /**
     * Reads the server address and port from environment variables
     * or uses their default values. Builds the endpoint that tells
     * Ice where to listen for incoming client requests.
     */
    private static String readEndpoint() {
        String host = System.getenv().getOrDefault("SERVER_HOST", "127.0.0.1");
        String portValue = System.getenv().getOrDefault("SERVER_PORT", "10000");

        int port = Integer.parseInt(portValue);

        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException(
                "SERVER_PORT debe estar entre 1 y 65535."
            );
        }

        String endpoint = "tcp -h \"" + host + "\" -p " + port;
        return endpoint;
    }

    /**
     * Initializes OpenCV and Ice. Makes the detector, which is the
     * object responsible for processing images, available to remote
     * clients and keeps the server running to receive their requests.
     */
    private static void startServer(String endpoint) {
        System.loadLibrary(Core.NATIVE_LIBRARY_NAME);

        String[] iceArgs = {"--Ice.MessageSizeMax=32768"};

        try (Communicator communicator = new Communicator(iceArgs)) {
            // Create the adapter that receives requests at the configured endpoint.
            ObjectAdapter adapter = communicator.createObjectAdapterWithEndpoints(
                "IceFace", endpoint
            );

            // Create the image processing object and its remote name.
            DetectorI detector = new DetectorI();
            Identity identity = new Identity("detector", "");

            // Register the detector and allow clients to access it.
            adapter.add(detector, identity);
            adapter.activate();

            // Configure an orderly shutdown when Ctrl+C is pressed.
            registerShutdownHook(communicator);

            System.out.printf("[INFO] Servidor iniciado en %s%n", endpoint);

            // Keep the server running until Ice is shut down.
            communicator.waitForShutdown();
        }

        System.out.printf("[INFO] Servidor detenido.%n");
    }

    /**
     * Configures an orderly shutdown when Ctrl+C is pressed.
     * Signals Ice to stop and waits for the main thread to finish
     * closing the communicator and releasing its resources.
     */
    private static void registerShutdownHook(Communicator communicator) {
        Thread mainThread = Thread.currentThread();

        Thread shutdownHook = new Thread(() -> {
            communicator.shutdown();

            try {
                mainThread.join();
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
            }
        });

        Runtime.getRuntime().addShutdownHook(shutdownHook);
    }
}

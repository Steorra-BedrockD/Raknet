package com.jaiden.steorra;

import com.jaiden.steorra.network.RakNetHandler;

import java.io.IOException;
import java.net.*;
import java.util.concurrent.*;

public final class RakNetServer {

    private final int port;
    private final DatagramSocket socket;
    private final ExecutorService recvExecutor;
    private final ExecutorService handlerExecutor;
    private final RakNetHandler handler;
    private volatile boolean running = false;

    private static final int RECV_BUFFER_SIZE = 2048;

    public RakNetServer(int port) throws SocketException {
        this.port = port;
        this.socket = new DatagramSocket(null);
        this.socket.setReuseAddress(true);
        this.socket.bind(new InetSocketAddress(port));

        int ioThreads = Math.max(2, Runtime.getRuntime().availableProcessors() / 2);
        this.recvExecutor = Executors.newFixedThreadPool(ioThreads, r -> {
            Thread t = new Thread(r, "raknet-recv");
            t.setDaemon(true);
            return t;
        });

        this.handlerExecutor = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "raknet-handler");
            t.setDaemon(true);
            return t;
        });

        this.handler = new RakNetHandler(this);
    }

    public void start() {
        if (running) return;
        running = true;

        System.out.printf("[RakNetServer] Starting on port %d (recvThreads=%d)%n", port, ((ThreadPoolExecutor) recvExecutor).getCorePoolSize());

        recvExecutor.execute(() -> {
            while (running && !socket.isClosed()) {
                byte[] buffer = new byte[RECV_BUFFER_SIZE];
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);

                try {
                    socket.receive(packet);
                    int len = packet.getLength();
                    byte[] data = new byte[len];
                    System.arraycopy(packet.getData(), packet.getOffset(), data, 0, len);
                    DatagramPacket copy = new DatagramPacket(data, data.length, packet.getSocketAddress());

                    handlerExecutor.execute(() -> {
                        try {
                            handler.handle(copy);
                        } catch (Throwable t) {
                            System.out.printf("[RakNetServer] Handler error from %s: %s%n", copy.getSocketAddress(), t.getMessage());
                            t.printStackTrace();
                        }
                    });
                } catch (SocketException se) {
                    if (running) {
                        System.out.println("[RakNetServer] Socket exception: " + se.getMessage());
                    }
                    break;
                } catch (IOException ioe) {
                    System.out.println("[RakNetServer] IO error while receiving packet: " + ioe.getMessage());
                }
            }
        });
    }

    public void send(byte[] data, SocketAddress address) {
        if (!running || socket.isClosed()) return;

        recvExecutor.execute(() -> {
            try {
                DatagramPacket dp = new DatagramPacket(data, data.length, address);
                socket.send(dp);
            } catch (IOException e) {
                System.out.printf("[RakNetServer] Failed to send to %s: %s%n", address, e.getMessage());
            }
        });
    }

    public void stop() {
        if (!running) return;
        running = false;
        System.out.println("[RakNetServer] Stopping...");

        try {
            socket.close();
        } catch (Exception ignored) {}

        shutdownExecutor(handlerExecutor, "handlerExecutor");
        shutdownExecutor(recvExecutor, "recvExecutor");

        try {
            handler.shutdown();
        } catch (Throwable t) {
            System.out.println("[RakNetServer] Error shutting handler: " + t.getMessage());
        }

        System.out.println("[RakNetServer] Stopped.");
    }

    private static void shutdownExecutor(ExecutorService ex, String name) {
        ex.shutdown();
        try {
            if (!ex.awaitTermination(1, TimeUnit.SECONDS)) {
                ex.shutdownNow();
            }
        } catch (InterruptedException ignored) {
            ex.shutdownNow();
            Thread.currentThread().interrupt();
        }
        System.out.printf("[RakNetServer] %s shutdown complete%n", name);
    }

    public static void main(String[] args) throws Exception {
        int port = 19132;
        if (args.length > 0) {
            try { port = Integer.parseInt(args[0]); } catch (NumberFormatException ignored) {}
        }
        final RakNetServer server = new RakNetServer(port);
        server.start();

        Runtime.getRuntime().addShutdownHook(new Thread(server::stop));
    }
}

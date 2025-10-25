package com.jaiden.steorra;

import java.util.Scanner;

public final class Main {

    private static RakNetServer server;

    public static void main(String[] args) {
        int port = 19132;
        if (args.length > 0) {
            try {
                port = Integer.parseInt(args[0]);
            } catch (NumberFormatException e) {
                System.out.println("[Main] Invalid port specified, using default: 19132");
            }
        }

        try {
            System.out.println("[Main] Starting Steorra RakNet Server on port " + port + "...");
            server = new RakNetServer(port);
            server.start();

           Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                System.out.println("\n[Main] Shutdown signal received, stopping server...");
                stopServer();
            }));

            try (Scanner scanner = new Scanner(System.in)) {
                while (true) {
                    System.out.print("> ");
                    String line = scanner.nextLine().trim().toLowerCase();
                    if (line.equals("stop") || line.equals("exit") || line.equals("quit")) {
                        stopServer();
                        break;
                    } else if (line.equals("help")) {
                        System.out.println("Commands: stop | exit | quit | help");
                    } else if (line.isEmpty()) {
                        continue;
                    } else {
                        System.out.println("Unknown command. Type 'help' for a list of commands.");
                    }
                }
            }

        } catch (Exception e) {
            System.err.println("[Main] Failed to start RakNetServer: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private static void stopServer() {
        try {
            if (server != null) {
                server.stop();
            }
        } catch (Exception e) {
            System.err.println("[Main] Error while stopping server: " + e.getMessage());
        }
        System.out.println("[Main] Server stopped. Goodbye!");
    }
}

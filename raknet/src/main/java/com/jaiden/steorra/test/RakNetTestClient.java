package com.jaiden.steorra.test;

import java.net.*;
import java.nio.ByteBuffer;
import java.util.Random;

import static com.jaiden.steorra.utils.BufferUtils.putTriad;

public class RakNetTestClient {
    private static final int PORT = 19132;
    private static final String HOST = "127.0.0.1";
    private static final Random RANDOM = new Random();

    public static void main(String[] args) {
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setSoTimeout(3000);
            InetAddress address = InetAddress.getByName(HOST);

            ByteBuffer request1 = ByteBuffer.allocate(1 + 16 + 1);
            request1.put((byte) 0x05);
            request1.put(new byte[16]);
            request1.put((byte) 407);
            socket.send(new DatagramPacket(request1.array(), request1.position(), address, PORT));
            System.out.println("[Client] Sent OPEN_CONNECTION_REQUEST_1");

            waitForPacket(socket, 0x06);
            System.out.println("[Client] Received OPEN_CONNECTION_REPLY_1");

            ByteBuffer request2 = ByteBuffer.allocate(1 + 16 + 8 + 2 + 1);
            request2.put((byte) 0x07);
            request2.put(new byte[16]); 
            long clientGuid = RANDOM.nextLong();
            request2.putLong(clientGuid); 
            request2.putShort((short) 1492);
            request2.put((byte) 0);
            socket.send(new DatagramPacket(request2.array(), request2.position(), address, PORT));
            System.out.println("[Client] Sent OPEN_CONNECTION_REQUEST_2");

            waitForPacket(socket, 0x08);
            System.out.println("[Client] Received OPEN_CONNECTION_REPLY_2, session established!");

            Thread.sleep(50);

            ByteBuffer ping = ByteBuffer.allocate(1 + 8);
            ping.put((byte) 0x00);
            long pingTime = System.currentTimeMillis();
            ping.putLong(pingTime);
            socket.send(new DatagramPacket(ping.array(), ping.position(), address, PORT));
            System.out.println("[Client] Sent CONNECTED_PING");

            byte[] payload = createMCPEPacket();
            ByteBuffer dataPacket = ByteBuffer.allocate(1 + 3 + 1 + 2 + payload.length);
            dataPacket.put((byte) 0x84); 
            putTriad(dataPacket, 0);
            dataPacket.put((byte) 0x00);
            dataPacket.putShort((short) payload.length);
            dataPacket.put(payload);
            socket.send(new DatagramPacket(dataPacket.array(), dataPacket.position(), address, PORT));
            System.out.println("[Client] Sent DATA_PACKET with payload (" + payload.length + " bytes)");

            listenForResponses(socket, 5000);

            System.out.println("[Client] Test complete.");

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void waitForPacket(DatagramSocket socket, int expectedId) throws Exception {
        byte[] buffer = new byte[4096];
        DatagramPacket response = new DatagramPacket(buffer, buffer.length);

        while (true) {
            socket.receive(response);
            ByteBuffer buf = ByteBuffer.wrap(response.getData(), 0, response.getLength());
            int pid = buf.get() & 0xFF;
            if (pid == expectedId) return;
        }
    }

    private static void listenForResponses(DatagramSocket socket, long durationMs) throws Exception {
        byte[] buffer = new byte[4096];
        DatagramPacket response = new DatagramPacket(buffer, buffer.length);
        long start = System.currentTimeMillis();

        while (System.currentTimeMillis() - start < durationMs) {
            try {
                socket.receive(response);
                ByteBuffer buf = ByteBuffer.wrap(response.getData(), 0, response.getLength());
                int pid = buf.get() & 0xFF;
                System.out.printf("[Client] Received 0x%02X (%d bytes) from %s%n", pid, response.getLength(), response.getSocketAddress());
            } catch (SocketTimeoutException ignored) {
            }
        }
    }

    private static byte[] createMCPEPacket() {
        String message = "Hello Minecraft Bedrock!";
        byte[] msgBytes = message.getBytes();
        ByteBuffer buf = ByteBuffer.allocate(1 + msgBytes.length);
        buf.put((byte) 0x01);
        buf.put(msgBytes);
        return buf.array();
    }
}

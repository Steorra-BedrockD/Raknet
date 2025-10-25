package com.jaiden.steorra.network;

import com.jaiden.steorra.RakNetServer;
import com.jaiden.steorra.utils.RakNetConstants;

import java.net.DatagramPacket;
import java.net.SocketAddress;
import java.nio.ByteBuffer;
import java.util.Map;
import java.util.concurrent.*;

public class RakNetHandler {

    private final RakNetServer server;
    private final ConcurrentHashMap<SocketAddress, RakNetSession> sessions = new ConcurrentHashMap<>();
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);

    public RakNetHandler(RakNetServer server) {
        this.server = server;

        scheduler.scheduleAtFixedRate(this::tickSessions, 50, 50, TimeUnit.MILLISECONDS);
    }

    public void handle(DatagramPacket packet) {
        SocketAddress address = packet.getSocketAddress();
        ByteBuffer buf = ByteBuffer.wrap(packet.getData(), 0, packet.getLength());
        if (!buf.hasRemaining()) return;

        int pid = buf.get() & 0xFF;
        RakNetSession session = sessions.get(address);

        if (session == null) {
            switch (pid) {
                case RakNetConstants.ID_UNCONNECTED_PING -> handleUnconnectedPing(buf, address);
                case RakNetConstants.ID_OPEN_CONNECTION_REQUEST_1 -> handleOpenConnectionRequest1(buf, address);
                case RakNetConstants.ID_OPEN_CONNECTION_REQUEST_2 -> handleOpenConnectionRequest2(buf, address);
                default -> System.out.printf("[RakNetHandler] Unknown or unexpected packet 0x%02X from %s%n", pid, address);
            }
            return;
        }

        session.handlePacket(pid, buf);
    }

    private void handleUnconnectedPing(ByteBuffer buf, SocketAddress address) {
        if (buf.remaining() < 8 + 16) return;
        long pingTime = buf.getLong();
        byte[] magic = new byte[16];
        buf.get(magic);

        String motd = "MCPE;Steorra Server;844;1.21.114;0;100;1234567890;Bedrock Dedicated Server;Survival;";

        byte[] motdBytes = motd.getBytes();
        ByteBuffer out = ByteBuffer.allocate(1 + 8 + 8 + 16 + 2 + motdBytes.length);
        out.put((byte) RakNetConstants.ID_UNCONNECTED_PONG);
        out.putLong(pingTime);
        out.putLong(System.currentTimeMillis());
        out.put(magic);
        out.putShort((short) motdBytes.length);
        out.put(motdBytes);

        server.send(slice(out), address);
    }

    private void handleOpenConnectionRequest1(ByteBuffer buf, SocketAddress address) {
        if (buf.remaining() < 16 + 1) return;
        byte[] magic = new byte[16];
        buf.get(magic);
        int protocol = buf.get() & 0xFF;

        ByteBuffer out = ByteBuffer.allocate(1 + 16 + 1 + 2);
        out.put((byte) RakNetConstants.ID_OPEN_CONNECTION_REPLY_1);
        out.put(magic);
        out.put((byte) protocol);
        out.putShort((short) 1492); 
        server.send(slice(out), address);

        System.out.printf("[RakNetHandler] Sent OPEN_CONNECTION_REPLY_1 to %s (protocol %d)%n", address, protocol);
    }

    private void handleOpenConnectionRequest2(ByteBuffer buf, SocketAddress address) {
        if (buf.remaining() < 16 + 8 + 2 + 1) return;
        byte[] magic = new byte[16];
        buf.get(magic);
        long clientGuid = buf.getLong();
        int mtuSize = Short.toUnsignedInt(buf.getShort());
        buf.get();

        ByteBuffer out = ByteBuffer.allocate(1 + 16 + 8 + 2 + 1);
        out.put((byte) RakNetConstants.ID_OPEN_CONNECTION_REPLY_2);
        out.put(magic);
        out.putLong(clientGuid);
        out.putShort((short) mtuSize);
        out.put((byte) 0);
        server.send(slice(out), address);

        RakNetSession session = new RakNetSession(server, address, this);
        sessions.put(address, session);
        System.out.printf("[RakNetHandler] Established new RakNet session with %s%n", address);
    }

    public void disconnect(SocketAddress address) {
        RakNetSession session = sessions.remove(address);
        if (session != null) {
            session.close();
            System.out.printf("[RakNetHandler] Session %s disconnected%n", address);
        }
    }

    private void tickSessions() {
        for (Map.Entry<SocketAddress, RakNetSession> e : sessions.entrySet()) {
            try {
                e.getValue().tick();
            } catch (Exception ex) {
                System.out.printf("[RakNetHandler] Error ticking session %s: %s%n", e.getKey(), ex.getMessage());
            }
        }
    }

    public void shutdown() {
        sessions.values().forEach(RakNetSession::close);
        scheduler.shutdownNow();
        sessions.clear();
        System.out.println("[RakNetHandler] Shutdown complete");
    }

    private static byte[] slice(ByteBuffer buf) {
        byte[] out = new byte[buf.position()];
        System.arraycopy(buf.array(), 0, out, 0, out.length);
        return out;
    }
}

package com.jaiden.steorra.network;

import com.jaiden.steorra.RakNetServer;
import com.jaiden.steorra.utils.AckManager;
import com.jaiden.steorra.utils.BufferUtils;
import com.jaiden.steorra.utils.FragmentBuffer;
import com.jaiden.steorra.utils.RakNetConstants;
import com.jaiden.steorra.utils.ZlibCompressor;

import java.net.SocketAddress;
import java.nio.ByteBuffer;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public class RakNetSession {
    private final RakNetServer server;
    private final SocketAddress address;
    private final RakNetHandler handler;
    private final AtomicInteger sendSequence = new AtomicInteger(0);
    private final AckManager ackManager = new AckManager();
    private final FragmentBuffer fragmentBuffer = new FragmentBuffer();
    private final ConcurrentSkipListMap<Integer, PendingPacket> pending = new ConcurrentSkipListMap<>();
    private static final ScheduledExecutorService SCHED = Executors.newScheduledThreadPool(1);
    private volatile long lastReceiveTime = System.currentTimeMillis();
    private volatile boolean closed = false;
    private static final long RESEND_INTERVAL_MS = 500;
    private static final long TIMEOUT_MS = 15_000;

    public RakNetSession(RakNetServer server, SocketAddress address, RakNetHandler handler) {
        this.server = server;
        this.address = address;
        this.handler = handler;
        SCHED.scheduleAtFixedRate(this::resendExpired, RESEND_INTERVAL_MS, RESEND_INTERVAL_MS, TimeUnit.MILLISECONDS);
    }
    public void handlePacket(int pid, ByteBuffer buf) {
        lastReceiveTime = System.currentTimeMillis();
        switch (pid) {
            default -> {
                if (pid >= RakNetConstants.ID_DATA_PACKET_0 && pid <= RakNetConstants.ID_DATA_PACKET_F) {
                    handleDataPacket(pid, buf);
                } else if (pid == RakNetConstants.ID_CONNECTED_PING) {
                    handleConnectedPing(buf);
                } else if (pid == RakNetConstants.ID_CONNECTED_PONG) {
                    handleConnectedPong(buf);
                } else if (pid == RakNetConstants.ID_ACK) {
                    handleAck(buf);
                } else if (pid == RakNetConstants.ID_NACK) {
                    handleNack(buf);
                } else {
                    System.out.printf("[RakNetSession] Unknown pid 0x%02X from %s%n", pid, address);
                }
            }
        }
    }

    private void handleDataPacket(int pid, ByteBuffer buf) {
        int seq = BufferUtils.getTriad(buf);
        while (buf.hasRemaining()) {
            int header = buf.get() & 0xFF;
            boolean hasSplit = (header & 0x10) != 0;
            int reliability = (header >> 5) & 0x07;
            int length = Short.toUnsignedInt(buf.getShort());
            int payloadBytes = length;
            byte[] payload = new byte[payloadBytes];
            buf.get(payload);

            if (hasSplit) {
                int splitCount = buf.getInt();
                int splitId = buf.getInt();
                int splitIndex = buf.getInt();
                fragmentBuffer.addFragment(splitId, splitIndex, payload, splitCount);
                if (fragmentBuffer.isComplete(splitId)) {
                    byte[] reassembled = fragmentBuffer.reassemble(splitId);
                    onEncapsulated(reliability, reassembled);
                }
            } else {
                onEncapsulated(reliability, payload);
            }
        }

        ackManager.markReceived(seq);
        sendAckIfNeeded();
    }

    private void onEncapsulated(int reliability, byte[] payload) {
        if (payload.length >= 2 && (payload[0] == 0x78 && (payload[1] == (byte)0x9C || payload[1] == (byte)0xDA))) {
            try {
                byte[] decompressed = ZlibCompressor.decompress(payload);
                System.out.printf("[RakNetSession] Received decompressed encapsulated payload (%d -> %d bytes) from %s%n",
                        payload.length, decompressed.length, address);
            } catch (Exception e) {
                System.out.printf("[RakNetSession] Failed to decompress payload from %s: %s%n", address, e.getMessage());
            }
        } else {
            System.out.printf("[RakNetSession] Received encapsulated payload (%d bytes) from %s%n", payload.length, address);
        }
    }

    private void handleConnectedPing(ByteBuffer buf) {
        long pingTime = buf.getLong();
        ByteBuffer out = ByteBuffer.allocate(1 + 8 + 8);
        out.put((byte) RakNetConstants.ID_CONNECTED_PONG);
        out.putLong(pingTime);
        out.putLong(System.currentTimeMillis());
        server.send(slice(out), address);
    }

    private void handleConnectedPong(ByteBuffer buf) {
    }

    private void handleAck(ByteBuffer buf) {
        while (buf.hasRemaining()) {
            int ackSeq = BufferUtils.getTriad(buf);
            PendingPacket pkt = pending.remove(ackSeq);
            if (pkt != null) {
                System.out.printf("[RakNetSession] ACK received for seq %d from %s%n", ackSeq, address);
            }
        }
    }

    private void handleNack(ByteBuffer buf) {
        while (buf.hasRemaining()) {
            int missing = BufferUtils.getTriad(buf);
            PendingPacket p = pending.get(missing);
            if (p != null) {
                server.send(p.data, address);
                System.out.printf("[RakNetSession] Retransmitted seq %d to %s on NACK%n", missing, address);
            }
        }
    }

    public void sendOpenConnectionReply1() {
        ByteBuffer out = ByteBuffer.allocate(1 + 8 + 16);
        out.put((byte) RakNetConstants.ID_OPEN_CONNECTION_REPLY_1);
        out.putLong(0L); // remember to fix this
        out.put(new byte[16]);
        server.send(slice(out), address);
    }

    public void sendReliable(byte[] payload) {
        int seq = sendSequence.getAndIncrement();
        ByteBuffer out = ByteBuffer.allocate(1 + 3 + 1 + 2 + payload.length);
        out.put((byte) RakNetConstants.ID_DATA_PACKET_0);
        BufferUtils.putTriad(out, seq);
        out.put((byte) 0x00);
        out.putShort((short) payload.length);
        out.put(payload);
        byte[] finalData = slice(out);
        pending.put(seq, new PendingPacket(seq, finalData, System.currentTimeMillis()));
        server.send(finalData, address);
    }

    private void sendAckIfNeeded() {
        if (ackManager.shouldSendNow()) {
            ByteBuffer out = ByteBuffer.allocate(1 + ackManager.size() * 3);
            out.put((byte) RakNetConstants.ID_ACK);
            for (Integer seq : ackManager.drain()) {
                BufferUtils.putTriad(out, seq);
            }
            server.send(slice(out), address);
        }
    }

    private void resendExpired() {
        if (closed) return;
        long now = System.currentTimeMillis();
        var it = pending.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            PendingPacket p = e.getValue();
            if (now - p.lastSent > RESEND_INTERVAL_MS) {
                server.send(p.data, address);
                p.lastSent = now;
            }
            if (now - p.createdAt > TIMEOUT_MS) {
                System.out.printf("[RakNetSession] Packet %d timeout for %s; disconnecting%n", p.sequence, address);
                handler.disconnect(address);
                close();
                return;
            }
        }
        if (now - lastReceiveTime > TIMEOUT_MS) {
            System.out.printf("[RakNetSession] Session idle timeout for %s%n", address);
            handler.disconnect(address);
            close();
        }
    }

    public void tick() {
        sendAckIfNeeded();
    }

    public void close() {
        closed = true;
        pending.clear();
        fragmentBuffer.clear();
    }

    private static byte[] slice(ByteBuffer b) {
        byte[] out = new byte[b.position()];
        System.arraycopy(b.array(), 0, out, 0, out.length);
        return out;
    }

    private static class PendingPacket {
        final int sequence;
        final byte[] data;
        long createdAt;
        volatile long lastSent;

        PendingPacket(int seq, byte[] data, long now) {
            this.sequence = seq;
            this.data = data;
            this.createdAt = now;
            this.lastSent = now;
        }
    }
}

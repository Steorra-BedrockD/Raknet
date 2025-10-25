package com.jaiden.steorra.utils;

import java.nio.ByteBuffer;

public final class BufferUtils {
    public static int getTriad(ByteBuffer buf) {
        int a = buf.get() & 0xFF;
        int b = buf.get() & 0xFF;
        int c = buf.get() & 0xFF;
        return a | (b << 8) | (c << 16);
    }

    public static void putTriad(ByteBuffer buf, int value) {
        buf.put((byte) (value & 0xFF));
        buf.put((byte) ((value >> 8) & 0xFF));
        buf.put((byte) ((value >> 16) & 0xFF));
    }
}

package com.jaiden.steorra.utils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

public final class ZlibCompressor {

    private ZlibCompressor() {
    }

    public static byte[] decompress(byte[] input) throws IOException {
        if (input == null || input.length == 0) {
            return new byte[0];
        }

        Inflater inflater = new Inflater();
        inflater.setInput(input);

        try (ByteArrayOutputStream out = new ByteArrayOutputStream(input.length)) {
            byte[] buffer = new byte[1024];
            while (!inflater.finished()) {
                int count;
                try {
                    count = inflater.inflate(buffer);
                } catch (DataFormatException e) {
                    throw new IOException("Invalid Zlib data format", e);
                }

                if (count == 0 && inflater.needsInput()) {
                    break;
                }

                out.write(buffer, 0, count);
            }
            return out.toByteArray();
        } finally {
            inflater.end();
        }
    }

    public static byte[] compress(byte[] input) throws IOException {
        if (input == null || input.length == 0) {
            return new byte[0];
        }

        Deflater deflater = new Deflater(Deflater.DEFAULT_COMPRESSION);
        deflater.setInput(input);
        deflater.finish();

        try (ByteArrayOutputStream out = new ByteArrayOutputStream(input.length)) {
            byte[] buffer = new byte[1024];
            while (!deflater.finished()) {
                int count = deflater.deflate(buffer);
                if (count == 0 && deflater.needsInput()) {
                    break;
                }
                out.write(buffer, 0, count);
            }
            return out.toByteArray();
        } finally {
            deflater.end();
        }
    }
}

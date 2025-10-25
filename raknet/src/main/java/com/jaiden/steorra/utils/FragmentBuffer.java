package com.jaiden.steorra.utils;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class FragmentBuffer {
    private final Map<Integer, FragmentSet> fragments = new ConcurrentHashMap<>();

    public void addFragment(int splitId, int index, byte[] data, int totalCount) {
        fragments.computeIfAbsent(splitId, id -> new FragmentSet(totalCount)).add(index, data);
    }

    public boolean isComplete(int splitId) {
        FragmentSet fs = fragments.get(splitId);
        return fs != null && fs.isComplete();
    }

    public byte[] reassemble(int splitId) {
        FragmentSet fs = fragments.remove(splitId);
        return fs != null ? fs.combine() : new byte[0];
    }

    public void clear() {
        fragments.clear();
    }

    private static class FragmentSet {
        private final byte[][] parts;
        private final int total;
        private int received = 0;

        FragmentSet(int total) {
            this.total = total;
            this.parts = new byte[total][];
        }

        void add(int index, byte[] data) {
            if (index >= 0 && index < total && parts[index] == null) {
                parts[index] = data;
                received++;
            }
        }

        boolean isComplete() {
            return received == total;
        }

        byte[] combine() {
            int len = 0;
            for (byte[] p : parts) len += p.length;
            byte[] combined = new byte[len];
            int pos = 0;
            for (byte[] p : parts) {
                System.arraycopy(p, 0, combined, pos, p.length);
                pos += p.length;
            }
            return combined;
        }
    }
}

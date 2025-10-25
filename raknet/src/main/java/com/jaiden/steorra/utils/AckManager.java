package com.jaiden.steorra.utils;

import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;

public final class AckManager {
    private final Queue<Integer> received = new ConcurrentLinkedQueue<>();
    private long lastAckSent = System.currentTimeMillis();

    public void markReceived(int seq) {
        received.add(seq);
    }

    public boolean shouldSendNow() {
        return !received.isEmpty() && (System.currentTimeMillis() - lastAckSent) > 100;
    }

    public Collection<Integer> drain() {
        List<Integer> list = new ArrayList<>();
        Integer s;
        while ((s = received.poll()) != null) list.add(s);
        lastAckSent = System.currentTimeMillis();
        return list;
    }

    public int size() {
        return received.size();
    }
}

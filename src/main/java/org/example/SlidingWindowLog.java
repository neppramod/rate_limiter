package org.example;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

public class SlidingWindowLog {
    private final long windowMillis;
    private final int capacity;
    private final ConcurrentHashMap<String, Deque<Long>> windowMap;

    public SlidingWindowLog(long windowMillis, int capacity) {
        this.windowMillis = windowMillis;
        this.capacity = capacity;
        windowMap = new ConcurrentHashMap<>();
    }

    public boolean allowRequest(String id, long currentTimeMillis) {
        Deque<Long> deque = windowMap.computeIfAbsent(id, x -> new ArrayDeque<>());

        synchronized (deque) {
            while (!deque.isEmpty() && deque.peekFirst() <= currentTimeMillis - windowMillis) deque.pollFirst();

            if (deque.size() < capacity) {
                deque.offerLast(currentTimeMillis);
                return true;
            }

            return false;
        }
    }
}

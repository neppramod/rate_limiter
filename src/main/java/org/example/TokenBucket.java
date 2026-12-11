package org.example;

import java.util.concurrent.ConcurrentHashMap;

public class TokenBucket {
    private final int capacity;
    private final double ratePerSec;
    private final ConcurrentHashMap<String, Bucket> buckets;

    public TokenBucket(int capacity, double ratePerSec) {
        this.capacity = capacity;
        this.ratePerSec = ratePerSec;
        this.buckets = new ConcurrentHashMap<>();
    }

    private static class Bucket {
        long lastTimeMillis;
        double tokens;

        public Bucket(double tokens, long lastTimeMillis) {
            this.tokens = tokens;
            this.lastTimeMillis = lastTimeMillis;
        }
    }

    public boolean allowRequest(String id, long currentTimeMillis) {
        Bucket bucket = buckets.computeIfAbsent(id, x -> new Bucket(capacity, currentTimeMillis));

        synchronized (bucket) {
            double elapsedSeconds = (currentTimeMillis - bucket.lastTimeMillis) / 1000.0;
            bucket.tokens = Math.min(capacity, bucket.tokens + elapsedSeconds * ratePerSec);
            bucket.lastTimeMillis = currentTimeMillis;

            if (bucket.tokens >= 1) {
                bucket.tokens--;
                return true;
            }

            return false;
        }
    }
}
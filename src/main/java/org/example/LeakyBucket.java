package org.example;

import java.util.concurrent.ConcurrentHashMap;

public class LeakyBucket {
    private final int capacity;
    private final double leakRatePerSec;
    private final ConcurrentHashMap<String, Bucket> buckets;

    public LeakyBucket(double leakRatePerSec, int capacity) {
        this.capacity = capacity;
        this.leakRatePerSec = leakRatePerSec;
        this.buckets = new ConcurrentHashMap<>();
    }

    private static class Bucket {
        long lastLeakTimeMillis;
        double water;  // tokens

        public Bucket(double water, long lastLeakTimeMillis) {
            this.water = water;
            this.lastLeakTimeMillis = lastLeakTimeMillis;
        }
    }

    public boolean allowRequest(String userId, long currentTimeMillis) {
        Bucket bucket = buckets.computeIfAbsent(userId, x -> new Bucket(0, currentTimeMillis));

        synchronized (bucket) {
            // Drain water leaked since last check

            if (currentTimeMillis > bucket.lastLeakTimeMillis) {
                double elapsedSeconds = (currentTimeMillis - bucket.lastLeakTimeMillis) / 1000.0;
                double leakedWater = elapsedSeconds * leakRatePerSec;

                bucket.water = Math.max(0.0, bucket.water - leakedWater);
                bucket.lastLeakTimeMillis = currentTimeMillis;
            }

            // use 1.0 so we don't have to do < in double
            if (bucket.water + 1.0 <= capacity) {
                bucket.water++;
                return true;
            }

            return false;
        }
    }
}

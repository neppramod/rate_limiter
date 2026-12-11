package org.example;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RateLimiterTest {

    // Helper to run N concurrent requests at the exact same timestamp for a single user
    private int runConcurrentBurst(int threadCount, Callable<Boolean> task)
            throws InterruptedException, ExecutionException {
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch readyLatch = new CountDownLatch(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        List<Future<Boolean>> futures = new ArrayList<>();

        for (int i = 0; i < threadCount; i++) {
            futures.add(executor.submit(() -> {
                readyLatch.countDown();
                startLatch.await(); // Release all threads simultaneously
                return task.call();
            }));
        }

        readyLatch.await();
        startLatch.countDown();

        int allowedCount = 0;
        for (Future<Boolean> future : futures) {
            if (Boolean.TRUE.equals(future.get())) {
                allowedCount++;
            }
        }

        executor.shutdown();
        return allowedCount;
    }

    @Nested
    @DisplayName("TokenBucket Tests")
    class TokenBucketTests {

        @Test
        void allowsInitialBurstAndRefillsOverTime() {
            TokenBucket limiter = new TokenBucket(3, 2.0); // capacity 3, 2 tokens/sec
            long t0 = 1000L;

            // Initial burst of 3 allowed
            assertTrue(limiter.allowRequest("user1", t0));
            assertTrue(limiter.allowRequest("user1", t0));
            assertTrue(limiter.allowRequest("user1", t0));
            assertFalse(limiter.allowRequest("user1", t0)); // Bucket empty

            // Advance 500ms -> refills 1 token (0.5s * 2.0)
            assertTrue(limiter.allowRequest("user1", t0 + 500));
            assertFalse(limiter.allowRequest("user1", t0 + 500));

            // Advance 5 seconds -> capped at max capacity (3)
            long tFuture = t0 + 5000;
            assertTrue(limiter.allowRequest("user1", tFuture));
            assertTrue(limiter.allowRequest("user1", tFuture));
            assertTrue(limiter.allowRequest("user1", tFuture));
            assertFalse(limiter.allowRequest("user1", tFuture));
        }

        @Test
        void isolatesUsersIndependently() {
            TokenBucket limiter = new TokenBucket(1, 1.0);
            assertTrue(limiter.allowRequest("alice", 1000L));
            assertFalse(limiter.allowRequest("alice", 1000L));
            assertTrue(limiter.allowRequest("bob", 1000L));
        }

        @Test
        void threadSafetyUnderConcurrentBurst() throws Exception {
            int capacity = 25;
            TokenBucket limiter = new TokenBucket(capacity, 1.0);
            int allowed = runConcurrentBurst(100, () -> limiter.allowRequest("shared-user", 1000L));
            assertEquals(capacity, allowed);
        }
    }

    @Nested
    @DisplayName("LeakyBucket Tests")
    class LeakyBucketTests {

        @Test
        void fillsUpToCapacityAndLeaksAtConstantRate() {
            LeakyBucket limiter = new LeakyBucket(2.0, 3); // 2 req/sec leak, capacity 3
            long t0 = 1000L;

            // Fill bucket to capacity 3
            assertTrue(limiter.allowRequest("user1", t0));
            assertTrue(limiter.allowRequest("user1", t0));
            assertTrue(limiter.allowRequest("user1", t0));
            assertFalse(limiter.allowRequest("user1", t0)); // Overflow

            // Advance 500ms -> leaks 1.0 unit (0.5s * 2.0)
            assertTrue(limiter.allowRequest("user1", t0 + 500));
            assertFalse(limiter.allowRequest("user1", t0 + 500));
        }

        @Test
        void ignoresOutOfOrderTimestampsWithoutNegativeLeak() {
            LeakyBucket limiter = new LeakyBucket(2.0, 2);
            assertTrue(limiter.allowRequest("user1", 2000L));
            assertTrue(limiter.allowRequest("user1", 2000L));
            // Out-of-order delayed request from 1500ms should not drain water
            assertFalse(limiter.allowRequest("user1", 1500L));
        }

        @Test
        void threadSafetyUnderConcurrentBurst() throws Exception {
            int capacity = 25;
            LeakyBucket limiter = new LeakyBucket(1.0, capacity);
            int allowed = runConcurrentBurst(100, () -> limiter.allowRequest("shared-user", 1000L));
            assertEquals(capacity, allowed);
        }
    }

    @Nested
    @DisplayName("SlidingWindowCounter Tests")
    class SlidingWindowCounterTests {

        @Test
        void smoothsTrafficAcrossWindowBoundaries() {
            SlidingWindowCounter limiter = new SlidingWindowCounter(1000L, 4);

            // Fill Window 1 (1000ms - 1999ms) with 4 requests
            assertTrue(limiter.allowRequest("user1", 1100L));
            assertTrue(limiter.allowRequest("user1", 1200L));
            assertTrue(limiter.allowRequest("user1", 1300L));
            assertTrue(limiter.allowRequest("user1", 1400L));
            assertFalse(limiter.allowRequest("user1", 1500L));

            // At 2500ms (50% into Window 2):
            // prevCount = 4, weight = 0.5 -> weightedCount = 2.0
            // Remaining budget in Window 2 = 4 - 2.0 = 2 requests
            assertTrue(limiter.allowRequest("user1", 2500L));  // 2.0 + 0 < 4 -> count becomes 1
            assertTrue(limiter.allowRequest("user1", 2500L));  // 2.0 + 1 < 4 -> count becomes 2
            assertFalse(limiter.allowRequest("user1", 2500L)); // 2.0 + 2 >= 4 -> rejected
        }

        @Test
        void resetsCompletelyAfterSkippingWindow() {
            SlidingWindowCounter limiter = new SlidingWindowCounter(1000L, 2);
            assertTrue(limiter.allowRequest("user1", 1000L));
            assertTrue(limiter.allowRequest("user1", 1000L));
            assertFalse(limiter.allowRequest("user1", 1000L));

            // Jump 2 windows ahead (3000ms) -> prevCount resets to 0
            assertTrue(limiter.allowRequest("user1", 3000L));
            assertTrue(limiter.allowRequest("user1", 3000L));
            assertFalse(limiter.allowRequest("user1", 3000L));
        }

        @Test
        void threadSafetyUnderConcurrentBurst() throws Exception {
            int capacity = 25;
            SlidingWindowCounter limiter = new SlidingWindowCounter(1000L, capacity);
            int allowed = runConcurrentBurst(100, () -> limiter.allowRequest("shared-user", 1000L));
            assertEquals(capacity, allowed);
        }
    }

    @Nested
    @DisplayName("SlidingWindowLog Tests")
    class SlidingWindowLogTests {

        @Test
        void enforcesExactRollingWindow() {
            SlidingWindowLog limiter = new SlidingWindowLog(1000L, 2);

            assertTrue(limiter.allowRequest("user1", 1000L));
            assertTrue(limiter.allowRequest("user1", 1600L));
            assertFalse(limiter.allowRequest("user1", 1999L));

            // At 2000ms, the 1000ms entry expires (1000 <= 2000 - 1000), freeing 1 slot
            assertTrue(limiter.allowRequest("user1", 2000L));
            // Second slot (1600ms) is still active until 2600ms
            assertFalse(limiter.allowRequest("user1", 2599L));
            assertTrue(limiter.allowRequest("user1", 2600L));
        }

        @Test
        void threadSafetyUnderConcurrentBurst() throws Exception {
            int capacity = 25;
            SlidingWindowLog limiter = new SlidingWindowLog(1000L, capacity);
            int allowed = runConcurrentBurst(100, () -> limiter.allowRequest("shared-user", 1000L));
            assertEquals(capacity, allowed);
        }
    }

    @Nested
    @DisplayName("TumblingWindow Tests")
    class TumblingWindowTests {

        @Test
        void resetsAtFixedWindowBoundariesAndRejectsStaleRequests() {
            TumblingWindow limiter = new TumblingWindow(1000L, 2);

            // Window 1 (1000ms - 1999ms)
            assertTrue(limiter.allowRequest("user1", 1100L));
            assertTrue(limiter.allowRequest("user1", 1900L));
            assertFalse(limiter.allowRequest("user1", 1999L));

            // Window 2 (2000ms - 2999ms) resets cleanly
            assertTrue(limiter.allowRequest("user1", 2000L));

            // Stale request from Window 1 arriving after Window 2 started is rejected
            assertFalse(limiter.allowRequest("user1", 1950L));

            // Active Window 2 counter was NOT wiped out by the stale request (1 slot left)
            assertTrue(limiter.allowRequest("user1", 2100L));
            assertFalse(limiter.allowRequest("user1", 2200L));
        }

        @Test
        void threadSafetyUnderConcurrentBurst() throws Exception {
            int capacity = 25;
            TumblingWindow limiter = new TumblingWindow(1000L, capacity);
            int allowed = runConcurrentBurst(100, () -> limiter.allowRequest("shared-user", 1000L));
            assertEquals(capacity, allowed);
        }
    }
}

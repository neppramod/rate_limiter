package org.example;

import java.util.concurrent.ConcurrentHashMap;

public class SlidingWindowCounter {
    private final int capacity;
    private final long windowMillis;
    private final ConcurrentHashMap<String, UserState> users;

    public SlidingWindowCounter(long windowMillis, int capacity) {
        this.capacity = capacity;
        this.windowMillis = windowMillis;
        users = new ConcurrentHashMap<>();
    }

    public boolean allowRequest(String userId, long currentTimeMillis) {
        long windowId = currentTimeMillis / windowMillis;
        UserState userState = users.computeIfAbsent(userId, x -> new UserState(windowId));

        synchronized (userState) {
            if (windowId > userState.windowId) {
                userState.prevCount = (userState.windowId + 1 == windowId) ? userState.currentCount : 0;
                userState.currentCount = 0;
                userState.windowId = windowId;
            }

            // Percentage of current window elapsed
            double elapsedRatio = (double) (currentTimeMillis % windowMillis) / windowMillis;
            double weightedCount = userState.prevCount * (1.0 - elapsedRatio) + userState.currentCount;

            if (weightedCount < capacity) {
                userState.currentCount++;
                return true;
            }

            return false;
        }
    }

    private static class UserState {
        long windowId;
        int currentCount;
        int prevCount;

        UserState(long windowId) {
            this.windowId = windowId;
        }
    }
}

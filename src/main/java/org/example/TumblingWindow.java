package org.example;

import java.util.concurrent.ConcurrentHashMap;

// aka. FixedWindowCounter
public class TumblingWindow {
    private final int capacity;
    private final long windowMillis;
    private final ConcurrentHashMap<String, Window> windows;

    public TumblingWindow(long windowMillis, int capacity) {
        this.windowMillis = windowMillis;
        this.capacity = capacity;
        windows = new ConcurrentHashMap<>();
    }

    public boolean allowRequest(String userId, long currentTimeMillis) {
        long currentWindowId = currentTimeMillis / windowMillis;
        Window window = windows.computeIfAbsent(userId, x -> new Window(currentWindowId, 0));

        synchronized(window) {

            // reject state request
            if (currentWindowId < window.windowId) return false;

            if (window.windowId < currentWindowId) {
                window.windowId = currentWindowId;
                window.count = 0;
            }

            if (window.count < capacity) {
                window.count++;
                return true;
            }

            return false;
        }
    }

    private static class Window {
        long windowId;
        int count;

        public Window(long windowId, int count) {
            this.windowId = windowId;
            this.count = count;
        }

    }
}

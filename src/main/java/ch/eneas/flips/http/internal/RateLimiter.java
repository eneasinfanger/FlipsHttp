package ch.eneas.flips.http.internal;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/**
 * Fixed-window limit per key. It fails closed: when too many keys are tracked at once, new keys are rejected.
 */
final class RateLimiter {
    static final int MAX_TRACKED = 50_000;

    record Decision(boolean allowed, long retryAfterSeconds) {
    }

    private record Window(long start, int count) {
    }

    private final int maxRequests;
    private final long windowNanos;
    private final LongSupplier nanoClock;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
    private volatile long lastPurge;

    RateLimiter(int maxRequests, long windowNanos, LongSupplier nanoClock) {
        this.maxRequests = maxRequests;
        this.windowNanos = windowNanos;
        this.nanoClock = nanoClock;
        lastPurge = nanoClock.getAsLong();
    }

    Decision check(String key) {
        long now = nanoClock.getAsLong();
        if (windows.size() >= MAX_TRACKED) {
            purge(now);
            if (windows.size() >= MAX_TRACKED && !windows.containsKey(key)) {
                return new Decision(false, 1);
            }
        }
        Window window = windows.compute(key, (k, w) ->
            w == null || now - w.start >= windowNanos ? new Window(now, 1) : new Window(w.start, w.count + 1));
        if (window.count <= maxRequests) {
            return new Decision(true, 0);
        }
        long remaining = window.start + windowNanos - now;
        return new Decision(false, Math.max(1, TimeUnit.NANOSECONDS.toSeconds(remaining) + 1));
    }

    private void purge(long now) {
        if (now - lastPurge < TimeUnit.SECONDS.toNanos(1)) {
            return;
        }
        lastPurge = now;
        windows.values().removeIf(w -> now - w.start >= windowNanos);
    }
}

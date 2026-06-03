package com.osudev.osutools.common;

/**
 * Simple thread-safe rate limiter (token bucket). Each {@link #acquire()}
 * advances a "next allowed" timestamp by
 * a fixed interval so calls are spaced at most {@code requestsPerSec} per second
 * across all threads.
 */
public class RateLimiter {

    private final long intervalNanos;
    private long nextAllowed = System.nanoTime();

    public RateLimiter(double requestsPerSec) {
        this.intervalNanos = (long) (1_000_000_000.0 / requestsPerSec);
    }

    /** Blocks until the caller is allowed to proceed. */
    public void acquire() {
        long waitNanos;
        synchronized (this) {
            long now = System.nanoTime();
            if (nextAllowed > now) {
                waitNanos = nextAllowed - now;
                nextAllowed += intervalNanos;
            } else {
                nextAllowed = now + intervalNanos;
                waitNanos = 0;
            }
        }
        if (waitNanos > 0) {
            try {
                Thread.sleep(waitNanos / 1_000_000, (int) (waitNanos % 1_000_000));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException("Interrupted while rate-limiting", e);
            }
        }
    }
}

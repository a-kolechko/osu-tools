package com.osudev.osutools.common;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimiterTest {

    @Test
    void spacesOutAcquisitions() {
        // 50/s => 20ms interval. 6 acquisitions => ~5 intervals of waiting (first is free).
        RateLimiter rl = new RateLimiter(50);
        long start = System.nanoTime();
        for (int i = 0; i < 6; i++) {
            rl.acquire();
        }
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;
        // 5 intervals * 20ms = 100ms; allow scheduling slack on the lower bound.
        assertThat(elapsedMs).isGreaterThanOrEqualTo(80);
    }
}

package com.osudev.osutools.rankedavgrank.model;

import java.time.Duration;
import java.time.Instant;

/**
 * Time window used to filter a user's ranked-play matches.
 */
public enum Period {
    DAY("last 24 hours", Duration.ofDays(1)),
    WEEK("last 7 days", Duration.ofDays(7)),
    MONTH("last 30 days", Duration.ofDays(30)),
    ALL("all time", null);

    private final String label;
    private final Duration lookback;

    Period(String label, Duration lookback) {
        this.label = label;
        this.lookback = lookback;
    }

    /** The earliest match end time to include, or {@code null} for no cutoff. */
    public Instant cutoff() {
        return lookback == null ? null : Instant.now().minus(lookback);
    }

    public String label() {
        return label;
    }
}

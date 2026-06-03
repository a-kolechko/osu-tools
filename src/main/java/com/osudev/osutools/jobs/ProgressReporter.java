package com.osudev.osutools.jobs;

/**
 * Handle a running job uses to report progress and log lines. The web UI polls
 * these values.
 */
public interface ProgressReporter {

    void setTotal(int total);

    /** Increment the completed counter by one. */
    void increment();

    /** Append a human-readable progress/log line. */
    void log(String message);
}

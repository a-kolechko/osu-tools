package com.osudev.osutools.jobs;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A background job and its live progress. Implements {@link ProgressReporter} so
 * the running task updates it directly. Serialized to the UI via {@link #toView()}.
 */
public class Job implements ProgressReporter {

    public enum Status { PENDING, RUNNING, SUCCEEDED, FAILED }

    private static final int MAX_LOG_LINES = 500;

    private final String id;
    private final String command;
    private final Instant createdAt = Instant.now();
    private final List<String> logLines = new CopyOnWriteArrayList<>();
    private final AtomicInteger current = new AtomicInteger();

    private volatile Status status = Status.PENDING;
    private volatile int total = 0;
    private volatile String resultArtifactId;
    private volatile String error;
    private volatile Instant finishedAt;

    public Job(String id, String command) {
        this.id = id;
        this.command = command;
    }

    public String id() {
        return id;
    }

    @Override
    public void setTotal(int total) {
        this.total = total;
    }

    @Override
    public void increment() {
        current.incrementAndGet();
    }

    @Override
    public void log(String message) {
        if (logLines.size() >= MAX_LOG_LINES) {
            logLines.remove(0);
        }
        logLines.add(message);
    }

    void markRunning() {
        status = Status.RUNNING;
    }

    void markSucceeded(String resultArtifactId) {
        this.resultArtifactId = resultArtifactId;
        this.status = Status.SUCCEEDED;
        this.finishedAt = Instant.now();
    }

    void markFailed(String error) {
        this.error = error;
        this.status = Status.FAILED;
        this.finishedAt = Instant.now();
    }

    public JobView toView() {
        return new JobView(id, command, status, current.get(), total,
                List.copyOf(logLines), resultArtifactId, error, createdAt, finishedAt);
    }

    /** Immutable snapshot for JSON serialization. */
    public record JobView(
            String id,
            String command,
            Status status,
            int current,
            int total,
            List<String> log,
            String resultArtifactId,
            String error,
            Instant createdAt,
            Instant finishedAt) {
    }
}

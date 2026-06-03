package com.osudev.osutools.jobs;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Runs long-running pipeline commands asynchronously so HTTP requests return
 * immediately with a job id the UI can poll. Streams progress via
 * {@link ProgressReporter}.
 */
@Service
public class JobService {

    private static final Logger log = LoggerFactory.getLogger(JobService.class);

    /** A unit of background work that reports progress and returns a result artifact id (nullable). */
    @FunctionalInterface
    public interface JobTask {
        String run(ProgressReporter progress) throws Exception;
    }

    private final ExecutorService executor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r);
        t.setName("job-" + t.threadId());
        t.setDaemon(true);
        return t;
    });

    private final Map<String, Job> jobs = new ConcurrentHashMap<>();

    public Job submit(String command, JobTask task) {
        Job job = new Job(UUID.randomUUID().toString(), command);
        jobs.put(job.id(), job);
        executor.submit(() -> {
            job.markRunning();
            try {
                String resultId = task.run(job);
                job.markSucceeded(resultId);
            } catch (Exception e) {
                log.warn("Job {} ({}) failed: {}", job.id(), command, e.toString());
                job.log("ERROR: " + e.getMessage());
                job.markFailed(e.getMessage() != null ? e.getMessage() : e.toString());
            }
        });
        return job;
    }

    public Job get(String id) {
        Job job = jobs.get(id);
        if (job == null) {
            throw new IllegalArgumentException("No such job: " + id);
        }
        return job;
    }

    @PreDestroy
    void shutdown() {
        executor.shutdownNow();
    }
}

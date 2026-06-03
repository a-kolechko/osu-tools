package com.osudev.osutools.popularmaps.service;

import com.osudev.osutools.jobs.ProgressReporter;
import com.osudev.osutools.popularmaps.model.BeatmapPopularity;
import com.osudev.osutools.workspace.ArtifactType;
import com.osudev.osutools.workspace.WorkspaceService;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Downloads beatmapsets referenced by a popularity/filtered/missing artifact via
 * beatmap mirrors, into a DOWNLOAD_DIR artifact.
 */
@Service
public class DownloadService {

    /** name → URL template; ordered by observed reliability. */
    private static final String[][] MIRRORS = {
            {"nerinyan", "https://api.nerinyan.moe/d/{id}?nv=1"},
            {"sayobot", "https://dl.sayobot.cn/beatmaps/download/novideo/{id}"},
            {"osu.direct", "https://osu.direct/api/d/{id}"},
            {"beatconnect", "https://beatconnect.io/b/{id}"},
    };

    private static final int CONCURRENCY = 5;

    private final WorkspaceService workspace;
    private final HttpClient http = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(30))
            .build();

    public DownloadService(WorkspaceService workspace) {
        this.workspace = workspace;
    }

    public String run(String inputArtifactId, ProgressReporter progress) {
        List<BeatmapPopularity> entries = workspace.readList(inputArtifactId, BeatmapPopularity.class);
        Set<Long> setIds = new LinkedHashSet<>();
        for (BeatmapPopularity e : entries) {
            setIds.add(e.beatmapsetId);
        }
        progress.setTotal(setIds.size());
        progress.log("Loaded " + entries.size() + " entries with " + setIds.size()
                + " unique beatmapsets to download");

        String artifactId = workspace.newId();
        Path dir = workspace.fileFor(artifactId, "downloads");
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new RuntimeException("Failed to create download dir " + dir, e);
        }

        AtomicInteger errors = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(CONCURRENCY)) {
            for (long setId : setIds) {
                futures.add(pool.submit(() -> {
                    try {
                        downloadBeatmapset(setId, dir);
                        progress.log("beatmapset " + setId + ": ok");
                    } catch (Exception ex) {
                        errors.incrementAndGet();
                        progress.log("beatmapset " + setId + ": ERROR: " + ex.getMessage());
                    } finally {
                        progress.increment();
                    }
                }));
            }
            for (Future<?> f : futures) {
                try {
                    f.get();
                } catch (Exception ignored) {
                    // per-task errors are already counted/logged above
                }
            }
        }

        int ok = setIds.size() - errors.get();
        workspace.register(artifactId, ArtifactType.DOWNLOAD_DIR,
                ok + "/" + setIds.size() + " beatmapsets"
                        + (errors.get() > 0 ? " (" + errors.get() + " errors)" : ""),
                "download", "downloads");
        progress.log("Done! Downloaded " + ok + "/" + setIds.size() + " beatmapsets. Artifact " + artifactId);
        return artifactId;
    }

    private void downloadBeatmapset(long beatmapsetId, Path outputDir) throws Exception {
        String lastErr = "";
        for (String[] mirror : MIRRORS) {
            String url = mirror[1].replace("{id}", Long.toString(beatmapsetId));
            for (int attempt = 1; attempt <= 2; attempt++) {
                if (attempt > 1) {
                    Thread.sleep(3000);
                }
                try {
                    HttpResponse<byte[]> resp = http.send(
                            HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(300)).GET().build(),
                            HttpResponse.BodyHandlers.ofByteArray());
                    if (resp.statusCode() / 100 != 2) {
                        lastErr = mirror[0] + " (attempt " + attempt + "): HTTP " + resp.statusCode();
                        continue;
                    }
                    String filename = resp.headers().firstValue("content-disposition")
                            .map(DownloadService::filenameFromDisposition)
                            .orElse(beatmapsetId + ".osz");
                    Files.write(outputDir.resolve(filename), resp.body());
                    return;
                } catch (IOException | InterruptedException e) {
                    if (e instanceof InterruptedException) {
                        Thread.currentThread().interrupt();
                    }
                    lastErr = mirror[0] + " (attempt " + attempt + "): " + e.getMessage();
                }
            }
        }
        throw new RuntimeException("all mirrors failed for beatmapset " + beatmapsetId + " (last: " + lastErr + ")");
    }

    private static String filenameFromDisposition(String disposition) {
        String name = null;
        int idx = disposition.indexOf("filename=");
        if (idx >= 0) {
            name = disposition.substring(idx + "filename=".length());
        } else {
            int idx2 = disposition.indexOf("filename*=UTF-8''");
            if (idx2 >= 0) {
                name = disposition.substring(idx2 + "filename*=UTF-8''".length());
            }
        }
        if (name == null) {
            return null;
        }
        // strip a trailing "; ..." and surrounding quotes
        int semi = name.indexOf(';');
        if (semi >= 0) {
            name = name.substring(0, semi);
        }
        name = name.trim();
        if (name.startsWith("\"") && name.endsWith("\"") && name.length() >= 2) {
            name = name.substring(1, name.length() - 1);
        }
        return sanitizeFilename(name);
    }

    private static String sanitizeFilename(String name) {
        StringBuilder sb = new StringBuilder(name.length());
        for (char c : name.toCharArray()) {
            sb.append(switch (c) {
                case '<', '>', ':', '"', '/', '\\', '|', '?', '*' -> '_';
                default -> c;
            });
        }
        return sb.toString();
    }
}

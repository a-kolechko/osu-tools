package com.osudev.osutools.popularmaps.web;

import com.osudev.osutools.common.LocalPathsProperties;
import com.osudev.osutools.jobs.Job;
import com.osudev.osutools.jobs.JobService;
import com.osudev.osutools.popularmaps.service.AnalyzeService;
import com.osudev.osutools.popularmaps.service.DownloadService;
import com.osudev.osutools.popularmaps.service.EnrichService;
import com.osudev.osutools.popularmaps.service.FetchPlayersService;
import com.osudev.osutools.popularmaps.service.FetchScoresService;
import com.osudev.osutools.popularmaps.service.FilterService;
import com.osudev.osutools.popularmaps.service.FilterService.FilterParams;
import com.osudev.osutools.popularmaps.service.FilterService.FilterResult;
import com.osudev.osutools.popularmaps.service.MissingService;
import com.osudev.osutools.popularmaps.service.PpIndexService;
import com.osudev.osutools.popularmaps.service.UserMapScoresService;
import com.osudev.osutools.workspace.Artifact;
import com.osudev.osutools.workspace.ArtifactType;
import com.osudev.osutools.workspace.WorkspaceService;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@RestController
@RequestMapping("/api/popular-maps")
public class PopularMapsController {

    private final JobService jobs;
    private final WorkspaceService workspace;
    private final FetchPlayersService fetchPlayers;
    private final FetchScoresService fetchScores;
    private final FilterService filter;
    private final UserMapScoresService userMapScores;
    private final DownloadService download;
    private final MissingService missing;
    private final EnrichService enrich;
    private final AnalyzeService analyze;
    private final PpIndexService ppIndex;
    private final LocalPathsProperties paths;

    public PopularMapsController(JobService jobs, WorkspaceService workspace,
                                 FetchPlayersService fetchPlayers, FetchScoresService fetchScores,
                                 FilterService filter, UserMapScoresService userMapScores,
                                 DownloadService download, MissingService missing,
                                 EnrichService enrich, AnalyzeService analyze,
                                 PpIndexService ppIndex, LocalPathsProperties paths) {
        this.jobs = jobs;
        this.workspace = workspace;
        this.fetchPlayers = fetchPlayers;
        this.fetchScores = fetchScores;
        this.filter = filter;
        this.userMapScores = userMapScores;
        this.download = download;
        this.missing = missing;
        this.enrich = enrich;
        this.analyze = analyze;
        this.ppIndex = ppIndex;
        this.paths = paths;
    }

    // ── request bodies ──

    public record FetchPlayersRequest(int minRank, int maxRank, List<String> countries) {
    }

    public record FetchScoresRequest(String playersArtifactId) {
    }

    public record FilterRequest(
            String inputArtifactId, List<String> mods, Double bpmMin, Double bpmMax,
            Double minStreamRatio, Double minStamina, Double minTech, Double minPpIndex,
            Double starMin, Double starMax, String sort, List<Long> excludedIds, Boolean pretty) {
    }

    public record UserMapScoresRequest(long beatmapId, long userId, String mode) {
    }

    public record DownloadRequest(String inputArtifactId) {
    }

    public record MissingRequest(String inputArtifactId, String dbPath) {
    }

    public record EnrichRequest(String inputArtifactId, String dbPath, String osuScoresPath,
                                String mcosuScoresPath) {
    }

    public record AnalyzeRequest(String inputArtifactId, String dbPath, String songsPath,
                                 Integer minPlaycount) {
    }

    public record AnalyzeLocalRequest(String dbPath, String songsPath, Double starMin, Double starMax) {
    }

    public record PpIndexRequest(String dbPath, String songsPath, Double starMin, Double starMax, String mods) {
    }

    // ── commands ──

    @PostMapping("/fetch-players")
    public Map<String, String> fetchPlayers(@RequestBody FetchPlayersRequest req) {
        Job job = jobs.submit("fetch-players",
                p -> fetchPlayers.run(req.minRank(), req.maxRank(), req.countries(), p));
        return Map.of("jobId", job.id());
    }

    @PostMapping("/fetch-scores")
    public Map<String, String> fetchScores(@RequestBody FetchScoresRequest req) {
        Job job = jobs.submit("fetch-scores", p -> fetchScores.run(req.playersArtifactId(), p));
        return Map.of("jobId", job.id());
    }

    @PostMapping("/filter")
    public FilterResult filter(@RequestBody FilterRequest req) {
        List<String> mods = (req.mods() == null ? List.<String>of() : req.mods()).stream()
                .map(s -> s.trim().toUpperCase()).filter(s -> !s.isEmpty()).toList();
        Set<Long> excluded = req.excludedIds() == null ? Set.of() : new HashSet<>(req.excludedIds());
        FilterParams params = new FilterParams(mods, req.bpmMin(), req.bpmMax(), req.minStreamRatio(),
                req.minStamina(), req.minTech(), req.minPpIndex(), req.starMin(), req.starMax(),
                req.sort(), excluded, Boolean.TRUE.equals(req.pretty()));
        return filter.run(req.inputArtifactId(), params);
    }

    @PostMapping("/user-map-scores")
    public UserMapScoresService.Result userMapScores(@RequestBody UserMapScoresRequest req) {
        return userMapScores.run(req.beatmapId(), req.userId(), req.mode());
    }

    @PostMapping("/download")
    public Map<String, String> download(@RequestBody DownloadRequest req) {
        Job job = jobs.submit("download", p -> download.run(req.inputArtifactId(), p));
        return Map.of("jobId", job.id());
    }

    @PostMapping("/missing")
    public Map<String, String> missing(@RequestBody MissingRequest req) {
        Job job = jobs.submit("missing", p -> missing.run(req.inputArtifactId(), req.dbPath(), p));
        return Map.of("jobId", job.id());
    }

    @PostMapping("/enrich")
    public Map<String, String> enrich(@RequestBody EnrichRequest req) {
        Job job = jobs.submit("enrich", p -> enrich.run(req.inputArtifactId(), req.dbPath(),
                req.osuScoresPath(), req.mcosuScoresPath(), p));
        return Map.of("jobId", job.id());
    }

    @PostMapping("/analyze")
    public Map<String, String> analyze(@RequestBody AnalyzeRequest req) {
        Job job = jobs.submit("analyze", p -> analyze.run(req.inputArtifactId(), req.dbPath(),
                req.songsPath(), req.minPlaycount(), p));
        return Map.of("jobId", job.id());
    }

    @PostMapping("/analyze-local")
    public Map<String, String> analyzeLocal(@RequestBody AnalyzeLocalRequest req) {
        Job job = jobs.submit("analyze-local", p -> analyze.runLocal(req.dbPath(), req.songsPath(),
                req.starMin(), req.starMax(), p));
        return Map.of("jobId", job.id());
    }

    @PostMapping("/pp-index")
    public Map<String, String> ppIndex(@RequestBody PpIndexRequest req) {
        Job job = jobs.submit("pp-index", p -> ppIndex.run(req.dbPath(), req.songsPath(),
                req.starMin(), req.starMax(), req.mods() == null ? "NM" : req.mods(), p));
        return Map.of("jobId", job.id());
    }

    @GetMapping("/config")
    public LocalPathsProperties config() {
        return paths;
    }

    // ── jobs ──

    @GetMapping("/jobs/{id}")
    public Job.JobView job(@PathVariable String id) {
        return jobs.get(id).toView();
    }

    // ── artifacts ──

    @GetMapping("/artifacts")
    public List<Artifact> artifacts(@RequestParam(required = false) String type) {
        if (type == null || type.isBlank()) {
            return workspace.list();
        }
        ArtifactType[] types = Stream.of(type.split(","))
                .map(String::trim).filter(s -> !s.isEmpty())
                .map(ArtifactType::valueOf).toArray(ArtifactType[]::new);
        return workspace.listByType(types);
    }

    @DeleteMapping("/artifacts/{id}")
    public Map<String, String> deleteArtifact(@PathVariable String id) {
        workspace.delete(id);
        return Map.of("status", "deleted");
    }

    @GetMapping("/artifacts/{id}/download")
    public ResponseEntity<Resource> downloadArtifact(@PathVariable String id) {
        Artifact a = workspace.get(id);
        Path path = workspace.resolvePath(id);
        if (a.type() == ArtifactType.DOWNLOAD_DIR || Files.isDirectory(path)) {
            throw new IllegalArgumentException("Artifact " + id + " is a directory; use /zip");
        }
        Resource res = new FileSystemResource(path);
        MediaType ct = a.fileName().endsWith(".json") ? MediaType.APPLICATION_JSON
                : MediaType.TEXT_PLAIN;
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + a.fileName() + "\"")
                .contentType(ct)
                .body(res);
    }

    @GetMapping("/artifacts/{id}/zip")
    public ResponseEntity<StreamingResponseBody> zipArtifact(@PathVariable String id) {
        Artifact a = workspace.get(id);
        Path dir = workspace.resolvePath(id);
        if (!Files.isDirectory(dir)) {
            throw new IllegalArgumentException("Artifact " + id + " is not a directory");
        }
        StreamingResponseBody body = out -> {
            try (ZipOutputStream zip = new ZipOutputStream(out);
                 Stream<Path> files = Files.walk(dir)) {
                for (Path p : (Iterable<Path>) files.filter(Files::isRegularFile)::iterator) {
                    zip.putNextEntry(new ZipEntry(dir.relativize(p).toString().replace('\\', '/')));
                    Files.copy(p, zip);
                    zip.closeEntry();
                }
            }
        };
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + a.id() + ".zip\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(body);
    }
}

package com.osudev.osutools.popularmaps.service;

import com.osudev.osutools.jobs.ProgressReporter;
import com.osudev.osutools.popularmaps.local.BeatmapAnalysis;
import com.osudev.osutools.popularmaps.local.BeatmapAnalysis.OsuFileData;
import com.osudev.osutools.popularmaps.local.BeatmapAnalysis.StaminaResult;
import com.osudev.osutools.popularmaps.local.BeatmapAnalysis.StreamResult;
import com.osudev.osutools.popularmaps.local.BeatmapAnalysis.TechResult;
import com.osudev.osutools.popularmaps.local.OsuDb;
import com.osudev.osutools.popularmaps.local.OsuDb.BeatmapDbInfo;
import com.osudev.osutools.popularmaps.model.BeatmapPopularity;
import com.osudev.osutools.workspace.Artifact;
import com.osudev.osutools.workspace.ArtifactType;
import com.osudev.osutools.workspace.WorkspaceService;
import org.springframework.stereotype.Service;

import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

import static com.osudev.osutools.popularmaps.local.BeatmapAnalysis.round2;

/**
 * Stream/stamina/tech analysis of local .osu files, for both the artifact-
 * enrichment and whole-library variants.
 */
@Service
public class AnalyzeService {

    private final WorkspaceService workspace;

    public AnalyzeService(WorkspaceService workspace) {
        this.workspace = workspace;
    }

    /** Enrich an existing maps artifact with stream/tech metrics from local .osu files. */
    public String run(String inputArtifactId, String dbPath, String songsPath, Integer minPlaycount,
                      ProgressReporter progress) {
        List<BeatmapPopularity> entries = workspace.readList(inputArtifactId, BeatmapPopularity.class);
        if (minPlaycount != null) {
            int before = entries.size();
            entries = entries.stream().filter(e -> e.playerCount >= minPlaycount).toList();
            progress.log("Filtered to " + entries.size() + " entries with player_count >= "
                    + minPlaycount + " (was " + before + ")");
        }
        progress.log("Loaded " + entries.size() + " entries");

        progress.log("Reading osu!.db from " + dbPath + "...");
        Map<Long, BeatmapDbInfo> byId = OsuDb.pathsById(OsuDb.parse(Path.of(dbPath)));
        progress.log("Found " + byId.size() + " beatmap paths in osu!.db");

        Path songs = Path.of(songsPath);
        progress.setTotal(entries.size());
        AtomicInteger notFound = new AtomicInteger();
        AtomicInteger parseErrors = new AtomicInteger();
        AtomicInteger analyzed = new AtomicInteger();

        entries.parallelStream().forEach(entry -> {
            try {
                BeatmapDbInfo info = byId.get(entry.beatmapId);
                if (info == null) {
                    notFound.incrementAndGet();
                    return;
                }
                if (info.stdStars() != null) {
                    entry.starRating = round2(info.stdStars());
                }
                OsuFileData data;
                try {
                    Path osuPath = songs.resolve(info.folder()).resolve(info.osuFilename());
                    data = BeatmapAnalysis.parseOsuFile(osuPath);
                } catch (Exception e) {
                    parseErrors.incrementAndGet();
                    return;
                }
                applyMetrics(entry, data);
                analyzed.incrementAndGet();
            } finally {
                progress.increment();
            }
        });
        progress.log("Analysis complete: " + analyzed.get() + " analyzed, " + notFound.get()
                + " not found, " + parseErrors.get() + " parse errors");

        List<BeatmapPopularity> sorted = entries.stream()
                .sorted(Comparator.comparingDouble((BeatmapPopularity e) ->
                        e.streamRatio != null ? e.streamRatio : 0.0).reversed())
                .toList();

        Artifact artifact = workspace.writeJson(ArtifactType.ANALYSIS, "analysis.json",
                analyzed.get() + " maps analyzed for streams/tech", "analyze", sorted);
        progress.log("Artifact " + artifact.id());
        return artifact.id();
    }

    /** Analyze every std beatmap in osu!.db within a star range (no input artifact). */
    public String runLocal(String dbPath, String songsPath, Double starMin, Double starMax,
                           ProgressReporter progress) {
        progress.log("Reading osu!.db from " + dbPath + "...");
        List<BeatmapDbInfo> all = OsuDb.parse(Path.of(dbPath));
        progress.log("Found " + all.size() + " beatmaps in osu!.db");

        List<BeatmapDbInfo> candidates = all.stream()
                .filter(info -> info.mode() == 0)
                .filter(info -> withinMin(starMin, info.stdStars()))
                .filter(info -> withinMax(starMax, info.stdStars()))
                .toList();
        progress.log("Selected " + candidates.size() + " std beatmaps after star filter (min="
                + starMin + ", max=" + starMax + ")");

        Path songs = Path.of(songsPath);
        progress.setTotal(candidates.size());
        AtomicInteger parseErrors = new AtomicInteger();

        List<BeatmapPopularity> entries = candidates.parallelStream()
                .map(info -> {
                    try {
                        OsuFileData data;
                        try {
                            Path osuPath = songs.resolve(info.folder()).resolve(info.osuFilename());
                            data = BeatmapAnalysis.parseOsuFile(osuPath);
                        } catch (Exception e) {
                            parseErrors.incrementAndGet();
                            return null;
                        }
                        BeatmapPopularity bp = new BeatmapPopularity();
                        bp.beatmapId = info.beatmapId();
                        bp.beatmapsetId = Math.max(0, info.beatmapsetId());
                        bp.title = info.title();
                        bp.version = info.version();
                        bp.mods = "NM";
                        bp.playerCount = 0;
                        bp.avgAccuracy = 0.0;
                        bp.ar = round2(data.ar());
                        bp.bpm = round2(BeatmapAnalysis.computeMainBpm(data.timingPoints(), data.hitObjects()));
                        bp.cs = round2(data.cs());
                        bp.starRating = info.stdStars() != null ? round2(info.stdStars()) : null;
                        applyMetrics(bp, data);
                        return bp;
                    } finally {
                        progress.increment();
                    }
                })
                .filter(Objects::nonNull)
                .sorted(Comparator.comparingDouble((BeatmapPopularity e) ->
                        e.techScore != null ? e.techScore : 0.0).reversed())
                .toList();

        progress.log("Analysis complete: " + entries.size() + " analyzed, " + parseErrors.get()
                + " parse errors");

        Artifact artifact = workspace.writeJson(ArtifactType.ANALYSIS, "analysis-local.json",
                entries.size() + " std maps analyzed (star " + starMin + "-" + starMax + ")",
                "analyze-local", entries);
        progress.log("Artifact " + artifact.id());
        return artifact.id();
    }

    private static void applyMetrics(BeatmapPopularity entry, OsuFileData data) {
        StreamResult sr = BeatmapAnalysis.analyzeStreams(data.timingPoints(), data.hitObjects(), data.cs());
        entry.streamRatio = sr.ratio();
        entry.longestStream = sr.longestStream();
        entry.totalCircles = sr.totalCircles();
        entry.streamCircles = sr.streamCircles();
        entry.streamCount = sr.streamCount();

        StaminaResult st = BeatmapAnalysis.staminaDrain(sr.streams());
        entry.staminaPeak = st.peakStrain();
        entry.staminaTotal = st.totalStrain();

        TechResult tech = BeatmapAnalysis.analyzeTech(data.timingPoints(), data.hitObjects(), data.sliders());
        entry.techScore = tech.techScore();
        entry.sliderRatio = tech.sliderRatio();
        entry.sliderAnchorsAvg = tech.sliderAnchorsAvg();
        entry.sliderSlidesAvg = tech.sliderSlidesAvg();
        entry.rhythmEntropy = tech.rhythmEntropy();
        entry.angleSharpness = tech.angleSharpness();
    }

    private static boolean withinMin(Double min, Double stars) {
        if (min == null) {
            return true;
        }
        return stars != null && stars >= min;
    }

    private static boolean withinMax(Double max, Double stars) {
        if (max == null) {
            return true;
        }
        return stars != null && stars <= max;
    }
}

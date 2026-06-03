package com.osudev.osutools.popularmaps.service;

import com.osudev.osutools.jobs.ProgressReporter;
import com.osudev.osutools.popularmaps.diff.OsuDifficulty;
import com.osudev.osutools.popularmaps.local.OsuDb;
import com.osudev.osutools.popularmaps.local.OsuDb.BeatmapDbInfo;
import com.osudev.osutools.popularmaps.model.BeatmapPopularity;
import com.osudev.osutools.workspace.Artifact;
import com.osudev.osutools.workspace.ArtifactType;
import com.osudev.osutools.workspace.WorkspaceService;
import org.springframework.stereotype.Service;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Computes a pp-efficiency index per std beatmap: 99% FC pp vs a fitted
 * pp-for-star baseline, using the osu! difficulty/pp implementation in the
 * {@code diff} package.
 */
@Service
public class PpIndexService {

    private static final double REF_ACCURACY = 99.0;

    private final WorkspaceService workspace;

    public PpIndexService(WorkspaceService workspace) {
        this.workspace = workspace;
    }

    public String run(String dbPath, String songsPath, Double starMin, Double starMax,
                      String modsStr, ProgressReporter progress) {
        int modBits = OsuDifficulty.modsToBits(modsStr);
        String modsLabel = (modsStr == null ? "NM" : modsStr).toUpperCase(Locale.ROOT);

        progress.log("Reading osu!.db from " + dbPath + "...");
        List<BeatmapDbInfo> all = OsuDb.parse(Path.of(dbPath));
        progress.log("Found " + all.size() + " beatmaps in osu!.db");

        List<BeatmapDbInfo> candidates = all.stream()
                .filter(i -> i.mode() == 0 && !i.folder().isEmpty() && !i.osuFilename().isEmpty())
                .filter(i -> starMin == null ? true : (i.stdStars() != null && i.stdStars() >= starMin))
                .filter(i -> starMax == null ? true : (i.stdStars() != null && i.stdStars() <= starMax))
                .toList();
        progress.setTotal(candidates.size());
        progress.log("Selected " + candidates.size() + " std beatmaps after star filter (min="
                + starMin + ", max=" + starMax + "). Computing " + REF_ACCURACY + "% FC pp (mods="
                + modsLabel + ")...");

        Path songs = Path.of(songsPath);
        AtomicInteger errors = new AtomicInteger();

        List<BeatmapPopularity> entries = candidates.parallelStream()
                .map(info -> {
                    try {
                        OsuDifficulty.Result r;
                        try {
                            r = OsuDifficulty.compute(songs.resolve(info.folder()).resolve(info.osuFilename()), modBits);
                        } catch (Exception e) {
                            errors.incrementAndGet();
                            return null;
                        }
                        if (!(Double.isFinite(r.star()) && Double.isFinite(r.pp()) && r.star() > 0 && r.pp() > 0)) {
                            errors.incrementAndGet();
                            return null;
                        }
                        BeatmapPopularity bp = new BeatmapPopularity();
                        bp.beatmapId = info.beatmapId();
                        bp.beatmapsetId = Math.max(0, info.beatmapsetId());
                        bp.title = info.title();
                        bp.version = info.version();
                        bp.mods = modsLabel;
                        bp.playerCount = 0;
                        bp.avgAccuracy = 0.0;
                        bp.ar = round2(r.ar());
                        bp.bpm = round2(r.bpm());
                        bp.cs = round2(r.cs());
                        bp.starRating = info.stdStars() != null ? round2(info.stdStars()) : null;
                        bp.refPp = round2(r.pp());
                        bp.ppStar = round2(r.star());
                        return bp;
                    } finally {
                        progress.increment();
                    }
                })
                .filter(java.util.Objects::nonNull)
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new));

        progress.log("Computed pp for " + entries.size() + " maps, " + errors.get() + " parse/calc errors");

        // Fit ln(pp) = a + b*ln(star) over (pp_star, ref_pp).
        List<double[]> points = new ArrayList<>();
        for (BeatmapPopularity e : entries) {
            if (e.ppStar != null && e.refPp != null && e.ppStar > 0 && e.refPp > 0) {
                points.add(new double[]{e.ppStar, e.refPp});
            }
        }
        if (points.size() < 2) {
            throw new IllegalStateException("not enough maps with valid pp/star to fit a baseline");
        }
        double[] ab = fitLogLog(points);
        double a = ab[0], b = ab[1];
        progress.log(String.format(Locale.US, "Baseline fit: ln(pp) = %.4f + %.4f*ln(star) (n=%d)",
                a, b, points.size()));

        for (BeatmapPopularity e : entries) {
            if (e.ppStar != null && e.refPp != null && e.ppStar > 0) {
                double expected = Math.exp(a + b * Math.log(e.ppStar));
                if (expected > 0) {
                    e.ppIndex = Math.round(e.refPp / expected * 1000.0) / 1000.0;
                }
            }
        }
        entries.sort(Comparator.comparingDouble((BeatmapPopularity e) ->
                e.ppIndex != null ? e.ppIndex : 0.0).reversed());

        Artifact artifact = workspace.writeJson(ArtifactType.PPINDEX, "ppindex.json",
                entries.size() + " maps pp-indexed (mods " + modsLabel + ", star " + starMin + "-"
                        + starMax + ")", "pp-index", entries);
        progress.log("Artifact " + artifact.id());
        return artifact.id();
    }

    private static double[] fitLogLog(List<double[]> points) {
        int n = points.size();
        double meanX = 0, meanY = 0;
        for (double[] p : points) {
            meanX += Math.log(p[0]);
            meanY += Math.log(p[1]);
        }
        meanX /= n;
        meanY /= n;
        double cov = 0, var = 0;
        for (double[] p : points) {
            double dx = Math.log(p[0]) - meanX;
            cov += dx * (Math.log(p[1]) - meanY);
            var += dx * dx;
        }
        double b = var > 1e-9 ? cov / var : 0;
        double a = meanY - b * meanX;
        return new double[]{a, b};
    }

    private static double round2(double x) {
        return Math.round(x * 100.0) / 100.0;
    }
}

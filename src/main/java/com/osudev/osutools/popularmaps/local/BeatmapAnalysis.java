package com.osudev.osutools.popularmaps.local;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Parses {@code .osu} files and computes stream / stamina / tech metrics
 * (slider density, snap entropy, angle sharpness, exponential stamina drain).
 *
 */
public final class BeatmapAnalysis {

    private BeatmapAnalysis() {
    }

    // ── parsed data ──

    public enum ObjectKind { CIRCLE, SLIDER, SPINNER }

    public record TimingPoint(double time, double beatLength) {
    }

    public record HitObject(double x, double y, double time, ObjectKind kind) {
    }

    public record SliderInfo(int anchors, int slides) {
    }

    public record OsuFileData(
            List<TimingPoint> timingPoints, List<HitObject> hitObjects,
            List<SliderInfo> sliders, double cs, double ar) {
    }

    public record StreamResult(double ratio, int longestStream, int totalCircles,
                               int streamCircles, int streamCount, List<StreamInfo> streams) {
    }

    public record StreamInfo(int noteCount, double bpm, double startTime, double endTime) {
    }

    public record StaminaResult(double peakStrain, double totalStrain) {
    }

    public record TechResult(double techScore, double sliderRatio, double sliderAnchorsAvg,
                             double sliderSlidesAvg, double rhythmEntropy, double angleSharpness) {
    }

    // ── .osu parser ──

    public static OsuFileData parseOsuFile(Path path) throws IOException {
        List<TimingPoint> timingPoints = new ArrayList<>();
        List<HitObject> hitObjects = new ArrayList<>();
        List<SliderInfo> sliders = new ArrayList<>();
        double cs = 4.0;
        double ar = 9.0;
        String section = "";

        for (String raw : Files.readAllLines(path)) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("//")) {
                continue;
            }
            if (line.startsWith("[") && line.endsWith("]")) {
                section = line.substring(1, line.length() - 1);
                continue;
            }
            switch (section) {
                case "Difficulty" -> {
                    if (line.startsWith("CircleSize:")) {
                        cs = parseD(line.substring("CircleSize:".length()).trim(), 4.0);
                    } else if (line.startsWith("ApproachRate:")) {
                        ar = parseD(line.substring("ApproachRate:".length()).trim(), 9.0);
                    }
                }
                case "TimingPoints" -> {
                    String[] parts = line.split(",");
                    if (parts.length >= 7) {
                        double time = parseD(parts[0], 0.0);
                        double beatLength = parseD(parts[1], 0.0);
                        int uninherited = parseI(parts[6].trim(), 0);
                        if (uninherited == 1 && beatLength > 0.0) {
                            timingPoints.add(new TimingPoint(time, beatLength));
                        }
                    }
                }
                case "HitObjects" -> {
                    String[] parts = line.split(",");
                    if (parts.length >= 4) {
                        double x = parseD(parts[0], 0.0);
                        double y = parseD(parts[1], 0.0);
                        double time = parseD(parts[2], 0.0);
                        int objType = parseI(parts[3], 0);
                        ObjectKind kind;
                        if ((objType & 1) != 0) {
                            kind = ObjectKind.CIRCLE;
                        } else if ((objType & 2) != 0) {
                            kind = ObjectKind.SLIDER;
                        } else if ((objType & 8) != 0) {
                            kind = ObjectKind.SPINNER;
                        } else {
                            kind = ObjectKind.CIRCLE;
                        }
                        if (kind == ObjectKind.SLIDER && parts.length >= 7) {
                            String curve = parts[5];
                            int anchors = Math.max(0, curve.split("\\|", -1).length - 1);
                            int slides = parseI(parts[6].trim(), 1);
                            sliders.add(new SliderInfo(anchors, slides));
                        }
                        hitObjects.add(new HitObject(x, y, time, kind));
                    }
                }
                default -> { /* ignore */ }
            }
        }
        return new OsuFileData(timingPoints, hitObjects, sliders, cs, ar);
    }

    // ── stream detection ──

    private static final int MIN_STREAM_LENGTH = 5;
    private static final double SNAP_TOLERANCE = 0.15;

    private static double getBeatLengthAt(List<TimingPoint> timingPoints, double time) {
        double bl = 500.0; // default 120 BPM
        for (TimingPoint tp : timingPoints) {
            if (tp.time() <= time) {
                bl = tp.beatLength();
            } else {
                break;
            }
        }
        return bl;
    }

    public static StreamResult analyzeStreams(List<TimingPoint> timingPoints, List<HitObject> hitObjects, double cs) {
        List<HitObject> circles = new ArrayList<>();
        for (HitObject o : hitObjects) {
            if (o.kind() == ObjectKind.CIRCLE) {
                circles.add(o);
            }
        }
        if (circles.size() < 2) {
            return new StreamResult(0.0, 0, circles.size(), 0, 0, List.of());
        }

        double circleRadius = 54.4 - 4.48 * cs;
        double maxStreamDist = circleRadius * 6.0;

        boolean[] isStreamPair = new boolean[circles.size() - 1];
        for (int i = 0; i < circles.size() - 1; i++) {
            double dt = circles.get(i + 1).time() - circles.get(i).time();
            double bl = getBeatLengthAt(timingPoints, circles.get(i).time());
            double quarter = bl / 4.0;
            double dx = circles.get(i + 1).x() - circles.get(i).x();
            double dy = circles.get(i + 1).y() - circles.get(i).y();
            double dist = Math.sqrt(dx * dx + dy * dy);
            boolean timeOk = Math.abs(dt / quarter - 1.0) < SNAP_TOLERANCE;
            boolean distOk = dist <= maxStreamDist;
            isStreamPair[i] = timeOk && distOk;
        }

        int streamCircles = 0;
        int longestStream = 0;
        int streamCount = 0;
        int runLen = 0;
        int runStart = 0;
        List<StreamInfo> streams = new ArrayList<>();

        for (int i = 0; i < isStreamPair.length; i++) {
            if (isStreamPair[i]) {
                if (runLen == 0) {
                    runStart = i;
                }
                runLen++;
            } else {
                if (runLen >= MIN_STREAM_LENGTH - 1) {
                    int circlesInStream = runLen + 1;
                    streamCircles += circlesInStream;
                    longestStream = Math.max(longestStream, circlesInStream);
                    streamCount++;
                    streams.add(makeStream(timingPoints, circles, runStart, runLen, circlesInStream));
                }
                runLen = 0;
            }
        }
        if (runLen >= MIN_STREAM_LENGTH - 1) {
            int circlesInStream = runLen + 1;
            streamCircles += circlesInStream;
            longestStream = Math.max(longestStream, circlesInStream);
            streamCount++;
            streams.add(makeStream(timingPoints, circles, runStart, runLen, circlesInStream));
        }

        int total = circles.size();
        double ratio = total > 0 ? round4((double) streamCircles / total) : 0.0;
        return new StreamResult(ratio, longestStream, total, streamCircles, streamCount, streams);
    }

    private static StreamInfo makeStream(List<TimingPoint> tps, List<HitObject> circles,
                                         int runStart, int runLen, int circlesInStream) {
        double startTime = circles.get(runStart).time();
        double endTime = circles.get(runStart + runLen).time();
        double sum = 0.0;
        for (int j = runStart; j < runStart + runLen; j++) {
            sum += getBeatLengthAt(tps, circles.get(j).time());
        }
        double avgBl = sum / runLen;
        return new StreamInfo(circlesInStream, 60000.0 / avgBl, startTime, endTime);
    }

    // ── stamina drain ──

    private static final double DRAIN_RATE_BASE = 0.008;
    private static final double RECOVERY_RATE = 0.003;

    private static double streamDrain(int notes, double bpm) {
        double tapsPerSec = bpm * 4.0 / 60.0;
        double drainRate = DRAIN_RATE_BASE * Math.pow(tapsPerSec / (180.0 * 4.0 / 60.0), 1.5);
        double durationSec = (notes - 1) / tapsPerSec;
        return (1.0 / drainRate) * (Math.exp(drainRate * durationSec) - 1.0);
    }

    private static double applyRecovery(double fatigue, double restMs) {
        return fatigue * Math.exp(-RECOVERY_RATE * restMs);
    }

    public static StaminaResult staminaDrain(List<StreamInfo> streams) {
        if (streams.isEmpty()) {
            return new StaminaResult(0.0, 0.0);
        }
        double fatigue = 0.0, peak = 0.0, total = 0.0;
        for (int i = 0; i < streams.size(); i++) {
            if (i > 0) {
                double restMs = Math.max(0.0, streams.get(i).startTime() - streams.get(i - 1).endTime());
                fatigue = applyRecovery(fatigue, restMs);
            }
            double drain = streamDrain(streams.get(i).noteCount(), streams.get(i).bpm());
            fatigue += drain;
            total += drain;
            peak = Math.max(peak, fatigue);
        }
        return new StaminaResult(round2(peak), round2(total));
    }

    // ── tech detection ──

    private static final double[] SNAPS = {1.0, 0.5, 1.0 / 3.0, 0.25, 1.0 / 6.0, 0.125};
    private static final double SNAP_BUCKET_TOLERANCE = 0.08;

    private static int classifySnap(double dt, double beatLength) {
        if (beatLength <= 0.0) {
            return SNAPS.length;
        }
        double q = dt / beatLength;
        for (int i = 0; i < SNAPS.length; i++) {
            if (Math.abs(q - SNAPS[i]) <= SNAP_BUCKET_TOLERANCE) {
                return i;
            }
        }
        return SNAPS.length;
    }

    public static TechResult analyzeTech(List<TimingPoint> timingPoints, List<HitObject> hitObjects,
                                         List<SliderInfo> sliders) {
        int total = hitObjects.size();
        if (total == 0) {
            return new TechResult(0, 0, 0, 0, 0, 0);
        }

        int sliderCount = sliders.size();
        double sliderRatio = (double) sliderCount / total;
        double avgAnchors = 0.0, avgSlides = 0.0;
        if (sliderCount > 0) {
            long a = 0, r = 0;
            for (SliderInfo s : sliders) {
                a += s.anchors();
                r += s.slides();
            }
            avgAnchors = (double) a / sliderCount;
            avgSlides = (double) r / sliderCount;
        }
        double anchorScore = clamp((avgAnchors - 2.0) / 4.0, 0.0, 1.0);
        double slidesScore = clamp(avgSlides - 1.0, 0.0, 1.0);
        double sliderComplexity = clamp(sliderRatio * 0.5 + anchorScore * 0.3 + slidesScore * 0.2, 0.0, 1.0);

        List<HitObject> timed = new ArrayList<>();
        for (HitObject o : hitObjects) {
            if (o.kind() != ObjectKind.SPINNER) {
                timed.add(o);
            }
        }
        int[] counts = new int[SNAPS.length + 1];
        int totalGaps = 0;
        if (timed.size() >= 2) {
            for (int i = 0; i < timed.size() - 1; i++) {
                double dt = timed.get(i + 1).time() - timed.get(i).time();
                double bl = getBeatLengthAt(timingPoints, timed.get(i).time());
                if (dt <= 0.0 || dt > bl * 2.5) {
                    continue;
                }
                counts[classifySnap(dt, bl)]++;
                totalGaps++;
            }
        }
        double rhythmEntropy = 0.0;
        if (totalGaps > 0) {
            double h = 0.0;
            for (int c : counts) {
                if (c == 0) {
                    continue;
                }
                double p = (double) c / totalGaps;
                h -= p * (Math.log(p) / Math.log(2));
            }
            double maxH = Math.log(counts.length) / Math.log(2);
            rhythmEntropy = clamp(h / maxH, 0.0, 1.0);
        }

        double angleSum = 0.0;
        int angleN = 0;
        if (timed.size() >= 3) {
            for (int i = 1; i < timed.size() - 1; i++) {
                double bl = getBeatLengthAt(timingPoints, timed.get(i).time());
                double dtA = timed.get(i).time() - timed.get(i - 1).time();
                double dtB = timed.get(i + 1).time() - timed.get(i).time();
                if (dtA <= 0.0 || dtB <= 0.0 || dtA > bl * 1.5 || dtB > bl * 1.5) {
                    continue;
                }
                double ax = timed.get(i - 1).x() - timed.get(i).x();
                double ay = timed.get(i - 1).y() - timed.get(i).y();
                double bx = timed.get(i + 1).x() - timed.get(i).x();
                double by = timed.get(i + 1).y() - timed.get(i).y();
                double la = Math.sqrt(ax * ax + ay * ay);
                double lb = Math.sqrt(bx * bx + by * by);
                if (la < 1.0 || lb < 1.0) {
                    continue;
                }
                double cos = clamp((ax * bx + ay * by) / (la * lb), -1.0, 1.0);
                double angle = Math.acos(cos);
                angleSum += (Math.PI - angle) / Math.PI;
                angleN++;
            }
        }
        double angleSharpness = angleN > 0 ? clamp(angleSum / angleN, 0.0, 1.0) : 0.0;

        double techScore = 0.4 * sliderComplexity + 0.3 * rhythmEntropy + 0.3 * angleSharpness;
        return new TechResult(round4(techScore), round4(sliderRatio), round4(avgAnchors),
                round4(avgSlides), round4(rhythmEntropy), round4(angleSharpness));
    }

    /** The BPM most heavily used by hit objects. */
    public static double computeMainBpm(List<TimingPoint> timingPoints, List<HitObject> hitObjects) {
        if (hitObjects.isEmpty()) {
            return timingPoints.isEmpty() ? 0.0 : 60000.0 / timingPoints.get(0).beatLength();
        }
        Map<Long, Integer> counts = new HashMap<>();
        for (HitObject ho : hitObjects) {
            double bl = getBeatLengthAt(timingPoints, ho.time());
            if (bl <= 0.0) {
                continue;
            }
            long bpm = Math.round(60000.0 / bl);
            counts.merge(bpm, 1, Integer::sum);
        }
        return counts.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(e -> (double) e.getKey())
                .orElse(0.0);
    }

    // ── helpers ──

    private static double parseD(String s, double def) {
        try {
            return Double.parseDouble(s.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static int parseI(String s, int def) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    public static double round2(double x) {
        return Math.round(x * 100.0) / 100.0;
    }

    public static double round4(double x) {
        return Math.round(x * 10000.0) / 10000.0;
    }
}

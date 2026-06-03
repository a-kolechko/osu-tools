package com.osudev.osutools.popularmaps.diff;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Full osu!standard beatmap parse for difficulty calculation: difficulty settings,
 * timing (incl. slider velocity), and hit objects with slider geometry + nested
 * objects (ticks / repeats / end), as consumed by the
 * difficulty calculator.
 */
public final class DiffBeatmap {

    public enum Type { CIRCLE, SLIDER, SPINNER }

    public enum NestedKind { TICK, REPEAT, END }

    public record Nested(double time, Vec2 pos, NestedKind kind) {
    }

    /** A hit object. Mutable fields are filled by stacking / preprocessing. */
    public static final class DiffObject {
        public Type type;
        public double startTime;
        public double endTime;
        public Vec2 pos;                 // raw start position

        // slider-only
        public SliderPath path;
        public int spanCount;
        public double spanDuration;
        public List<Nested> nested = List.of();

        // filled later
        public int stackHeight;
        public Vec2 stackedPos;
        public Vec2 lazyEndPosition;
        public double lazyTravelDistance;
        public double lazyTravelTime;

        public double endTime() {
            return endTime;
        }
    }

    public double hp = 5, cs = 5, od = 5, ar = 5;
    public double sliderMultiplier = 1.4, sliderTickRate = 1;
    public double stackLeniency = 0.7;
    public int mode = 0;
    public double mainBpm = 0;
    public final List<DiffObject> objects = new ArrayList<>();

    private record Timing(double time, double beatLength, boolean uninherited) {
    }

    public static DiffBeatmap parse(Path file) throws IOException {
        DiffBeatmap m = new DiffBeatmap();
        List<Timing> timings = new ArrayList<>();
        List<String[]> rawObjects = new ArrayList<>();
        boolean arSet = false;
        String section = "";

        for (String raw : Files.readAllLines(file)) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("//")) {
                continue;
            }
            if (line.startsWith("[") && line.endsWith("]")) {
                section = line.substring(1, line.length() - 1);
                continue;
            }
            switch (section) {
                case "General" -> {
                    if (line.startsWith("Mode:")) {
                        m.mode = (int) pd(line.substring(5), 0);
                    } else if (line.startsWith("StackLeniency:")) {
                        m.stackLeniency = pd(line.substring(14), 0.7);
                    }
                }
                case "Difficulty" -> {
                    if (line.startsWith("HPDrainRate:")) m.hp = pd(line.substring(12), 5);
                    else if (line.startsWith("CircleSize:")) m.cs = pd(line.substring(11), 5);
                    else if (line.startsWith("OverallDifficulty:")) m.od = pd(line.substring(18), 5);
                    else if (line.startsWith("ApproachRate:")) { m.ar = pd(line.substring(13), 5); arSet = true; }
                    else if (line.startsWith("SliderMultiplier:")) m.sliderMultiplier = pd(line.substring(17), 1.4);
                    else if (line.startsWith("SliderTickRate:")) m.sliderTickRate = pd(line.substring(15), 1);
                }
                case "TimingPoints" -> {
                    String[] p = line.split(",");
                    if (p.length >= 2) {
                        double time = pd(p[0], 0);
                        double beat = pd(p[1], 0);
                        boolean uninherited = p.length < 7 || pi(p[6].trim(), 1) == 1;
                        timings.add(new Timing(time, beat, uninherited));
                    }
                }
                case "HitObjects" -> rawObjects.add(line.split(","));
                default -> { }
            }
        }
        if (!arSet) {
            m.ar = m.od; // very old maps: AR follows OD
        }
        timings.sort((a, b) -> Double.compare(a.time, b.time));
        for (String[] p : rawObjects) {
            DiffObject o = m.parseObject(p, timings);
            if (o != null) {
                m.objects.add(o);
            }
        }
        m.objects.sort((a, b) -> Double.compare(a.startTime, b.startTime));
        m.mainBpm = computeMainBpm(m.objects, timings);
        return m;
    }

    private static double computeMainBpm(List<DiffObject> objects, List<Timing> timings) {
        if (objects.isEmpty()) {
            for (Timing t : timings) {
                if (t.uninherited && t.beatLength > 0) {
                    return 60000.0 / t.beatLength;
                }
            }
            return 0;
        }
        java.util.Map<Long, Integer> counts = new java.util.HashMap<>();
        for (DiffObject o : objects) {
            double bl = beatLengthAt(timings, o.startTime);
            if (bl <= 0) {
                continue;
            }
            counts.merge(Math.round(60000.0 / bl), 1, Integer::sum);
        }
        return counts.entrySet().stream()
                .max(java.util.Map.Entry.comparingByValue())
                .map(e -> (double) e.getKey())
                .orElse(0.0);
    }

    private DiffObject parseObject(String[] p, List<Timing> timings) {
        if (p.length < 4) {
            return null;
        }
        double x = pd(p[0], 0), y = pd(p[1], 0), time = pd(p[2], 0);
        int objType = pi(p[3], 0);
        DiffObject o = new DiffObject();
        o.pos = new Vec2(x, y);
        o.startTime = time;
        if ((objType & 1) != 0) {
            o.type = Type.CIRCLE;
            o.endTime = time;
        } else if ((objType & 2) != 0 && p.length >= 7) {
            buildSlider(o, p, timings);
        } else if ((objType & 8) != 0) {
            o.type = Type.SPINNER;
            o.endTime = p.length >= 6 ? pd(p[5], time) : time;
        } else {
            o.type = Type.CIRCLE;
            o.endTime = time;
        }
        return o;
    }

    private void buildSlider(DiffObject o, String[] p, List<Timing> timings) {
        o.type = Type.SLIDER;
        String[] curve = p[5].split("\\|");
        char curveType = curve[0].charAt(0);
        List<Vec2> cps = new ArrayList<>();
        cps.add(o.pos);
        for (int i = 1; i < curve.length; i++) {
            String[] xy = curve[i].split(":");
            cps.add(new Vec2(pd(xy[0], 0), pd(xy[1], 0)));
        }
        int slides = pi(p[6].trim(), 1);
        double pixelLength = p.length >= 8 ? pd(p[7], 0) : 0;

        double beatLength = beatLengthAt(timings, o.startTime);
        double sv = svMultiplierAt(timings, o.startTime);
        double scoringDistance = 100.0 * sliderMultiplier * sv;
        double velocity = scoringDistance / beatLength;             // px/ms
        double tickDistance = scoringDistance / sliderTickRate;     // px

        o.path = new SliderPath(curveType, cps, pixelLength);
        o.spanCount = slides;
        o.spanDuration = velocity > 0 ? pixelLength / velocity : 0;
        o.endTime = o.startTime + o.spanDuration * slides;
        o.nested = generateNested(o, pixelLength, velocity, tickDistance);
    }

    /** Ticks + repeats + end, in chronological order (positions on the raw path). */
    private static List<Nested> generateNested(DiffObject o, double length, double velocity, double tickDistance) {
        List<Nested> nested = new ArrayList<>();
        if (velocity <= 0 || length <= 0) {
            return nested;
        }
        double minFromEnd = velocity * 10; // skip ticks within ~10ms of the end
        for (int span = 0; span < o.spanCount; span++) {
            double spanStart = o.startTime + span * o.spanDuration;
            boolean reversed = (span % 2) == 1;
            double d = tickDistance;
            while (d <= length - minFromEnd) {
                double pathDist = reversed ? (length - d) : d;
                double t = spanStart + d / velocity;
                nested.add(new Nested(t, o.path.positionAtDistance(pathDist), NestedKind.TICK));
                d += tickDistance;
            }
            double spanEnd = spanStart + o.spanDuration;
            if (span < o.spanCount - 1) {
                Vec2 pos = reversed ? o.path.positionAtDistance(0) : o.path.positionAtDistance(length);
                nested.add(new Nested(spanEnd, pos, NestedKind.REPEAT));
            }
        }
        boolean finalReversed = ((o.spanCount - 1) % 2) == 1;
        Vec2 endPos = finalReversed ? o.path.positionAtDistance(0) : o.path.positionAtDistance(length);
        double fullDuration = o.spanDuration * o.spanCount;
        double tailTime = Math.max(o.startTime + fullDuration / 2.0, o.endTime - 36); // legacy last-tick leniency
        nested.add(new Nested(tailTime, endPos, NestedKind.END));
        return nested;
    }

    private static double beatLengthAt(List<Timing> timings, double time) {
        double bl = 500;
        for (Timing t : timings) {
            if (t.uninherited && t.beatLength > 0 && t.time <= time) {
                bl = t.beatLength;
            } else if (t.time > time) {
                break;
            }
        }
        return bl;
    }

    private static double svMultiplierAt(List<Timing> timings, double time) {
        double sv = 1.0;
        for (Timing t : timings) {
            if (t.time > time) {
                break;
            }
            if (t.uninherited) {
                sv = 1.0;
            } else if (t.beatLength < 0) {
                sv = -100.0 / t.beatLength;
            }
        }
        return sv;
    }

    private static double pd(String s, double def) {
        try {
            return Double.parseDouble(s.trim());
        } catch (Exception e) {
            return def;
        }
    }

    private static int pi(String s, int def) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return def;
        }
    }
}

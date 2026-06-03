package com.osudev.osutools.popularmaps.diff;

import com.osudev.osutools.popularmaps.diff.DiffBeatmap.DiffObject;
import com.osudev.osutools.popularmaps.diff.DiffBeatmap.Type;

import java.util.ArrayList;
import java.util.List;

/**
 * Applies mods, the osu! stacking algorithm, and builds {@link OsuDifficultyObject}s.
 */
public final class Preprocessor {

    private static final double OBJECT_RADIUS = 64.0;
    private static final double STACK_DISTANCE = 3.0;

    public record Result(List<OsuDifficultyObject> objects, double radius,
                         double cs, double ar, double od) {
    }

    private Preprocessor() {
    }

    /** difficultyRange(d): maps a 0–10 stat to [min..mid..max] (osu! piecewise). */
    public static double difficultyRange(double d, double min, double mid, double max) {
        if (d > 5) {
            return mid + (max - mid) * (d - 5) / 5;
        }
        if (d < 5) {
            return mid - (mid - min) * (5 - d) / 5;
        }
        return mid;
    }

    public static Result process(DiffBeatmap m, DiffMods mods) {
        double cs = mods.adjustCs(m.cs);
        double ar = mods.adjust(m.ar);
        double od = mods.adjust(m.od);

        double scale = (1.0 - 0.7 * (cs - 5) / 5) / 2.0;
        double radius = OBJECT_RADIUS * scale;
        double preempt = difficultyRange(ar, 1800, 1200, 450); // map time, no clock rate

        applyStacking(m.objects, preempt, m.stackLeniency);
        double stackOffsetPerHeight = scale * -6.4;
        for (DiffObject o : m.objects) {
            double off = o.stackHeight * stackOffsetPerHeight;
            o.stackedPos = new Vec2(o.pos.x() + off, o.pos.y() + off);
        }

        List<OsuDifficultyObject> objs = new ArrayList<>();
        for (int i = 1; i < m.objects.size(); i++) {
            DiffObject base = m.objects.get(i);
            DiffObject last = m.objects.get(i - 1);
            DiffObject lastLast = i > 1 ? m.objects.get(i - 2) : null;
            OsuDifficultyObject o = new OsuDifficultyObject(base, last, lastLast, i, mods.clockRate, radius);
            if (!objs.isEmpty()) {
                o.prev = objs.get(objs.size() - 1);
            }
            objs.add(o);
        }
        return new Result(objs, radius, cs, ar, od);
    }

    private static Vec2 endPosition(DiffObject o) {
        return o.type == Type.SLIDER && o.path != null ? o.path.endPosition() : o.pos;
    }

    /** osu! stacking (the post-2014 algorithm). Sets {@code stackHeight} on each object. */
    private static void applyStacking(List<DiffObject> objs, double preempt, double stackLeniency) {
        int n = objs.size();
        double stackThreshold = preempt * stackLeniency;

        for (int i = n - 1; i > 0; i--) {
            int idxN = i;
            DiffObject objectI = objs.get(i);
            if (objectI.stackHeight != 0 || objectI.type == Type.SPINNER) {
                continue;
            }
            if (objectI.type == Type.CIRCLE) {
                while (--idxN >= 0) {
                    DiffObject objectN = objs.get(idxN);
                    if (objectN.type == Type.SPINNER) {
                        continue;
                    }
                    if (objectI.startTime - objectN.endTime > stackThreshold) {
                        break;
                    }
                    if (objectN.type == Type.SLIDER
                            && endPosition(objectN).distance(objectI.pos) < STACK_DISTANCE) {
                        int offset = objectI.stackHeight - objectN.stackHeight + 1;
                        for (int j = idxN + 1; j <= i; j++) {
                            if (endPosition(objectN).distance(objs.get(j).pos) < STACK_DISTANCE) {
                                objs.get(j).stackHeight -= offset;
                            }
                        }
                        break;
                    }
                    if (objectN.pos.distance(objectI.pos) < STACK_DISTANCE) {
                        objectN.stackHeight = objectI.stackHeight + 1;
                        objectI = objectN;
                    }
                }
            } else if (objectI.type == Type.SLIDER) {
                while (--idxN >= 0) {
                    DiffObject objectN = objs.get(idxN);
                    if (objectN.type == Type.SPINNER) {
                        continue;
                    }
                    if (objectI.startTime - objectN.startTime > stackThreshold) {
                        break;
                    }
                    if (endPosition(objectN).distance(objectI.pos) < STACK_DISTANCE) {
                        objectN.stackHeight = objectI.stackHeight + 1;
                        objectI = objectN;
                    }
                }
            }
        }
    }
}

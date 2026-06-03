package com.osudev.osutools.popularmaps.diff;

import java.util.ArrayList;
import java.util.List;

/**
 * Approximates an osu! slider's curve into a polyline and exposes position-at-distance.
 * Supports the bezier, perfect-circle,
 * linear and catmull curve types. Slider <em>timing</em> comes from the file's pixel length, so curve
 * approximation only affects positions (tick / end), not duration.
 */
public final class SliderPath {

    private static final double BEZIER_TOLERANCE = 0.25;
    private static final double CIRCULAR_ARC_TOLERANCE = 0.1;

    private final List<Vec2> path = new ArrayList<>();
    private final List<Double> cumulative = new ArrayList<>();
    private final double expectedLength;

    public SliderPath(char type, List<Vec2> controlPoints, double expectedLength) {
        this.expectedLength = expectedLength;
        buildPath(type, controlPoints);
        computeCumulativeLength();
    }

    public double length() {
        return expectedLength;
    }

    public Vec2 positionAt(double progress) {
        return positionAtDistance(progress * expectedLength);
    }

    /** Position along the path at the given distance (clamped to [0, expectedLength]). */
    public Vec2 positionAtDistance(double d) {
        if (path.isEmpty()) {
            return new Vec2(0, 0);
        }
        if (path.size() == 1) {
            return path.get(0);
        }
        double target = Math.max(0.0, Math.min(d, totalComputedLength()));
        int i = 1;
        while (i < cumulative.size() && cumulative.get(i) < target) {
            i++;
        }
        if (i >= path.size()) {
            return path.get(path.size() - 1);
        }
        double segStart = cumulative.get(i - 1);
        double segLen = cumulative.get(i) - segStart;
        Vec2 a = path.get(i - 1);
        Vec2 b = path.get(i);
        if (segLen <= 1e-9) {
            return a;
        }
        double t = (target - segStart) / segLen;
        return a.add(b.sub(a).scale(t));
    }

    public Vec2 endPosition() {
        return positionAtDistance(expectedLength);
    }

    private double totalComputedLength() {
        return cumulative.isEmpty() ? 0.0 : cumulative.get(cumulative.size() - 1);
    }

    // ── path construction ──

    private void buildPath(char type, List<Vec2> cps) {
        if (cps.size() < 2) {
            path.addAll(cps);
            return;
        }
        switch (type) {
            case 'L' -> {
                path.addAll(cps); // linear: straight through every control point
            }
            case 'P' -> {
                if (cps.size() != 3) {
                    bezierSegments(cps);
                } else {
                    List<Vec2> arc = approximateCircularArc(cps.get(0), cps.get(1), cps.get(2));
                    if (arc.isEmpty()) {
                        bezierSegments(cps); // collinear → bezier fallback
                    } else {
                        path.addAll(arc);
                    }
                }
            }
            case 'C' -> approximateCatmull(cps);
            default -> bezierSegments(cps); // 'B'
        }
    }

    /** Split bezier control points at repeated points and approximate each sub-segment. */
    private void bezierSegments(List<Vec2> cps) {
        List<Vec2> segment = new ArrayList<>();
        Vec2 prev = null;
        for (int i = 0; i < cps.size(); i++) {
            Vec2 p = cps.get(i);
            if (prev != null && p.x() == prev.x() && p.y() == prev.y()) {
                if (segment.size() >= 2) {
                    approximateBezier(segment);
                }
                segment = new ArrayList<>();
            }
            segment.add(p);
            prev = p;
        }
        if (segment.size() >= 2) {
            approximateBezier(segment);
        }
    }

    private void approximateBezier(List<Vec2> cps) {
        if (!path.isEmpty()) {
            // avoid duplicating the join point between segments
        }
        List<Vec2> out = new ArrayList<>();
        out.add(cps.get(0));
        flattenBezier(cps.toArray(new Vec2[0]), out, 0);
        appendPoints(out);
    }

    private static void flattenBezier(Vec2[] p, List<Vec2> out, int depth) {
        if (depth > 32 || isBezierFlat(p)) {
            out.add(p[p.length - 1]);
            return;
        }
        Vec2[] left = new Vec2[p.length];
        Vec2[] right = new Vec2[p.length];
        subdivide(p, left, right);
        flattenBezier(left, out, depth + 1);
        flattenBezier(right, out, depth + 1);
    }

    private static boolean isBezierFlat(Vec2[] p) {
        Vec2 a = p[0];
        Vec2 b = p[p.length - 1];
        for (int i = 1; i < p.length - 1; i++) {
            if (distanceToSegment(p[i], a, b) > BEZIER_TOLERANCE) {
                return false;
            }
        }
        return true;
    }

    /** de Casteljau split at t=0.5. */
    private static void subdivide(Vec2[] p, Vec2[] l, Vec2[] r) {
        int n = p.length;
        Vec2[] mid = p.clone();
        for (int i = 0; i < n; i++) {
            l[i] = mid[0];
            r[n - i - 1] = mid[n - i - 1];
            for (int j = 0; j < n - i - 1; j++) {
                mid[j] = mid[j].add(mid[j + 1]).scale(0.5);
            }
        }
    }

    private static double distanceToSegment(Vec2 p, Vec2 a, Vec2 b) {
        Vec2 ab = b.sub(a);
        double len2 = ab.dot(ab);
        if (len2 <= 1e-12) {
            return p.distance(a);
        }
        double t = Math.max(0, Math.min(1, p.sub(a).dot(ab) / len2));
        return p.distance(a.add(ab.scale(t)));
    }

    private List<Vec2> approximateCircularArc(Vec2 a, Vec2 b, Vec2 c) {
        double aSq = b.sub(c).dot(b.sub(c));
        double bSq = a.sub(c).dot(a.sub(c));
        double cSq = a.sub(b).dot(a.sub(b));
        if (Math.abs(aSq) < 1e-9 || Math.abs(bSq) < 1e-9 || Math.abs(cSq) < 1e-9) {
            return List.of();
        }
        double s = aSq * (bSq + cSq - aSq);
        double t = bSq * (aSq + cSq - bSq);
        double u = cSq * (aSq + bSq - cSq);
        double sum = s + t + u;
        if (Math.abs(sum) < 1e-9) {
            return List.of(); // collinear
        }
        Vec2 center = a.scale(s).add(b.scale(t)).add(c.scale(u)).scale(1.0 / sum);
        Vec2 dA = a.sub(center);
        Vec2 dC = c.sub(center);
        double radius = dA.length();

        double thetaStart = Math.atan2(dA.y(), dA.x());
        double thetaEnd = Math.atan2(dC.y(), dC.x());
        while (thetaEnd < thetaStart) {
            thetaEnd += 2 * Math.PI;
        }
        double dir = 1;
        double thetaRange = thetaEnd - thetaStart;
        // Decide arc direction so it passes through b.
        Vec2 orthoAtoC = new Vec2(c.y() - a.y(), -(c.x() - a.x()));
        if (orthoAtoC.dot(b.sub(a)) < 0) {
            dir = -1;
            thetaRange = 2 * Math.PI - thetaRange;
        }
        int points = (radius <= CIRCULAR_ARC_TOLERANCE) ? 2
                : Math.max(2, (int) Math.ceil(thetaRange / (2 * Math.acos(1 - CIRCULAR_ARC_TOLERANCE / radius))));
        List<Vec2> out = new ArrayList<>(points);
        for (int i = 0; i < points; i++) {
            double fraction = (double) i / (points - 1);
            double theta = thetaStart + dir * fraction * thetaRange;
            out.add(new Vec2(Math.cos(theta) * radius, Math.sin(theta) * radius).add(center));
        }
        return out;
    }

    private void approximateCatmull(List<Vec2> cps) {
        final int detail = 50;
        List<Vec2> out = new ArrayList<>();
        for (int i = 0; i < cps.size() - 1; i++) {
            Vec2 v1 = i > 0 ? cps.get(i - 1) : cps.get(i);
            Vec2 v2 = cps.get(i);
            Vec2 v3 = i < cps.size() - 1 ? cps.get(i + 1) : v2.scale(2).sub(v1);
            Vec2 v4 = i < cps.size() - 2 ? cps.get(i + 2) : v3.scale(2).sub(v2);
            for (int c = 0; c < detail; c++) {
                out.add(catmull(v1, v2, v3, v4, (double) c / detail));
                out.add(catmull(v1, v2, v3, v4, (double) (c + 1) / detail));
            }
        }
        appendPoints(out);
    }

    private static Vec2 catmull(Vec2 v1, Vec2 v2, Vec2 v3, Vec2 v4, double t) {
        double t2 = t * t;
        double t3 = t2 * t;
        double x = 0.5 * (2 * v2.x() + (-v1.x() + v3.x()) * t
                + (2 * v1.x() - 5 * v2.x() + 4 * v3.x() - v4.x()) * t2
                + (-v1.x() + 3 * v2.x() - 3 * v3.x() + v4.x()) * t3);
        double y = 0.5 * (2 * v2.y() + (-v1.y() + v3.y()) * t
                + (2 * v1.y() - 5 * v2.y() + 4 * v3.y() - v4.y()) * t2
                + (-v1.y() + 3 * v2.y() - 3 * v3.y() + v4.y()) * t3);
        return new Vec2(x, y);
    }

    private void appendPoints(List<Vec2> pts) {
        for (Vec2 p : pts) {
            if (path.isEmpty()) {
                path.add(p);
            } else {
                Vec2 last = path.get(path.size() - 1);
                if (last.x() != p.x() || last.y() != p.y()) {
                    path.add(p);
                }
            }
        }
    }

    private void computeCumulativeLength() {
        cumulative.clear();
        if (path.isEmpty()) {
            return;
        }
        cumulative.add(0.0);
        double total = 0.0;
        for (int i = 1; i < path.size(); i++) {
            total += path.get(i).distance(path.get(i - 1));
            cumulative.add(total);
        }
    }
}

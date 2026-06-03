package com.osudev.osutools.popularmaps.diff;

import com.osudev.osutools.popularmaps.diff.DiffBeatmap.DiffObject;
import com.osudev.osutools.popularmaps.diff.DiffBeatmap.Nested;
import com.osudev.osutools.popularmaps.diff.DiffBeatmap.NestedKind;
import com.osudev.osutools.popularmaps.diff.DiffBeatmap.Type;

/**
 * Per-object difficulty attributes (delta/strain time, jump/travel distances, angle)
 * plus the slider lazy-cursor computation.
 */
public final class OsuDifficultyObject {

    public static final double NORMALIZED_RADIUS = 50.0;
    public static final double MIN_DELTA_TIME = 25.0;
    private static final double MAXIMUM_SLIDER_RADIUS = NORMALIZED_RADIUS * 2.4;
    private static final double ASSUMED_SLIDER_RADIUS = NORMALIZED_RADIUS * 1.8;
    private static final double CIRCLESIZE_BUFF_THRESHOLD = 30.0;

    public final DiffObject base;
    public final int index;
    public OsuDifficultyObject prev; // previous difficulty object (linked after construction)
    public double deltaTime;
    public double strainTime;
    public double lazyJumpDistance;
    public double minimumJumpDistance;
    public double minimumJumpTime;
    public double travelDistance;
    public double travelTime;
    public double angle = Double.NaN;

    private final double radius;
    private final double scalingFactor;

    public OsuDifficultyObject(DiffObject base, DiffObject last, DiffObject lastLast,
                               int index, double clockRate, double radius) {
        this.base = base;
        this.index = index;
        this.radius = radius;
        double sf = NORMALIZED_RADIUS / radius;
        if (radius < CIRCLESIZE_BUFF_THRESHOLD) {
            sf *= 1 + Math.min(CIRCLESIZE_BUFF_THRESHOLD - radius, 5) / 50.0;
        }
        this.scalingFactor = sf;

        this.deltaTime = (base.startTime - last.startTime) / clockRate;
        this.strainTime = Math.max(deltaTime, MIN_DELTA_TIME);
        setDistances(last, lastLast, clockRate);
    }

    private void setDistances(DiffObject last, DiffObject lastLast, double clockRate) {
        if (base.type == Type.SLIDER) {
            computeSliderCursorPosition(base);
            travelDistance = base.lazyTravelDistance;
            travelTime = Math.max(base.lazyTravelTime / clockRate, MIN_DELTA_TIME);
        }
        if (base.type == Type.SPINNER || last.type == Type.SPINNER) {
            return;
        }

        Vec2 lastCursor = endCursorPosition(last);
        lazyJumpDistance = base.stackedPos.scale(scalingFactor).sub(lastCursor.scale(scalingFactor)).length();
        minimumJumpTime = strainTime;
        minimumJumpDistance = lazyJumpDistance;

        if (last.type == Type.SLIDER) {
            double lastTravelTime = Math.max(last.lazyTravelTime / clockRate, MIN_DELTA_TIME);
            minimumJumpTime = Math.max(strainTime - lastTravelTime, MIN_DELTA_TIME);
            Vec2 tailPos = last.nested.isEmpty()
                    ? last.stackedPos
                    : last.nested.get(last.nested.size() - 1).pos().add(last.stackedPos.sub(last.pos));
            double tailJumpDistance = tailPos.sub(base.stackedPos).length() * scalingFactor;
            minimumJumpDistance = Math.max(0, Math.min(
                    lazyJumpDistance - (MAXIMUM_SLIDER_RADIUS - ASSUMED_SLIDER_RADIUS),
                    tailJumpDistance - MAXIMUM_SLIDER_RADIUS));
        }

        if (lastLast != null && lastLast.type != Type.SPINNER) {
            Vec2 lastLastCursor = endCursorPosition(lastLast);
            Vec2 v1 = lastLastCursor.sub(last.stackedPos);
            Vec2 v2 = base.stackedPos.sub(lastCursor);
            double dot = v1.dot(v2);
            double det = v1.x() * v2.y() - v1.y() * v2.x();
            angle = Math.abs(Math.atan2(det, dot));
        }
    }

    private Vec2 endCursorPosition(DiffObject o) {
        if (o.type == Type.SLIDER) {
            computeSliderCursorPosition(o);
            return o.lazyEndPosition != null ? o.lazyEndPosition : o.stackedPos;
        }
        return o.stackedPos;
    }

    private void computeSliderCursorPosition(DiffObject s) {
        if (s.lazyEndPosition != null) {
            return;
        }
        Vec2 off = s.stackedPos.sub(s.pos);
        double duration = s.spanDuration * s.spanCount;
        double lastNestedTime = s.nested.isEmpty() ? s.endTime
                : s.nested.get(s.nested.size() - 1).time();
        double trackingEndTime = Math.max(s.startTime + duration / 2.0, lastNestedTime);
        s.lazyTravelTime = trackingEndTime - s.startTime;

        // approximate end position from the tracking end time (with span reversal)
        double endTimeMin = s.spanDuration > 0 ? s.lazyTravelTime / s.spanDuration : 0;
        double frac = endTimeMin % 2;
        endTimeMin = frac >= 1 ? 1 - (frac - 1) : frac; // mirror within a span
        Vec2 lazyEndApprox = s.path.positionAt(Math.max(0, Math.min(1, endTimeMin))).add(off);

        Vec2 cursor = s.stackedPos;
        s.lazyTravelDistance = 0;
        for (int i = 0; i < s.nested.size(); i++) {
            Nested n = s.nested.get(i);
            Vec2 currPos = n.pos().add(off);
            Vec2 currMovement = currPos.sub(cursor);
            double currLen = scalingFactor * currMovement.length();
            double required = ASSUMED_SLIDER_RADIUS;
            boolean last = i == s.nested.size() - 1;

            if (last) {
                Vec2 lazyMovement = lazyEndApprox.sub(cursor);
                if (lazyMovement.length() < currMovement.length()) {
                    currMovement = lazyMovement;
                }
                currLen = scalingFactor * currMovement.length();
            } else if (n.kind() == NestedKind.REPEAT) {
                required = NORMALIZED_RADIUS;
            }

            if (currLen > required) {
                cursor = cursor.add(currMovement.scale((currLen - required) / currLen));
                currLen *= (currLen - required) / currLen;
                s.lazyTravelDistance += currLen;
            }
            if (last) {
                s.lazyEndPosition = cursor;
            }
        }
        if (s.lazyEndPosition == null) {
            s.lazyEndPosition = cursor;
        }
    }
}

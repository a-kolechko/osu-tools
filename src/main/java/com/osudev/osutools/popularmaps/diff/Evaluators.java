package com.osudev.osutools.popularmaps.diff;

import com.osudev.osutools.popularmaps.diff.DiffBeatmap.Type;

/**
 * Per-object difficulty evaluators (aim / speed / rhythm / flashlight),
 * implementing the osu!standard difficulty model. The bonus formulas follow
 * the documented osu! difficulty algorithm.
 */
public final class Evaluators {

    private Evaluators() {
    }

    // ── Aim ──

    static final class Aim {
        static final double WIDE_ANGLE_MULTIPLIER = 1.5;
        static final double ACUTE_ANGLE_MULTIPLIER = 1.95;
        static final double SLIDER_MULTIPLIER = 1.35;
        static final double VELOCITY_CHANGE_MULTIPLIER = 0.75;

        static double evaluate(OsuDifficultyObject curr, boolean withSliders) {
            OsuDifficultyObject last = curr.prev;
            if (curr.base.type == Type.SPINNER || last == null || last.base.type == Type.SPINNER) {
                return 0;
            }
            OsuDifficultyObject lastLast = last.prev;

            double currVelocity = curr.lazyJumpDistance / curr.strainTime;
            if (withSliders && last.base.type == Type.SLIDER && last.travelTime > 0) {
                double travelVel = last.travelDistance / last.travelTime;
                double moveVel = curr.minimumJumpDistance / curr.minimumJumpTime;
                currVelocity = Math.max(currVelocity, moveVel + travelVel);
            }
            double prevVelocity = last.lazyJumpDistance / last.strainTime;
            if (withSliders && lastLast != null && lastLast.base.type == Type.SLIDER && lastLast.travelTime > 0) {
                double travelVel = lastLast.travelDistance / lastLast.travelTime;
                double moveVel = last.minimumJumpDistance / last.minimumJumpTime;
                prevVelocity = Math.max(prevVelocity, moveVel + travelVel);
            }

            double wideAngleBonus = 0, acuteAngleBonus = 0, sliderBonus = 0, velocityChangeBonus = 0;
            double aimStrain = currVelocity;

            if (Math.max(curr.strainTime, last.strainTime) < 1.25 * Math.min(curr.strainTime, last.strainTime)
                    && !Double.isNaN(curr.angle) && !Double.isNaN(last.angle)
                    && lastLast != null && !Double.isNaN(lastLast.angle)) {
                double currAngle = curr.angle;
                double lastAngle = last.angle;
                double angleBonus = Math.min(currVelocity, prevVelocity);

                wideAngleBonus = calcWideAngleBonus(currAngle);
                acuteAngleBonus = calcAcuteAngleBonus(currAngle);

                wideAngleBonus *= angleBonus * (1 - Math.min(wideAngleBonus, Math.pow(calcWideAngleBonus(lastAngle), 3)));
                acuteAngleBonus *= 0.5 + 0.5 * (1 - Math.min(acuteAngleBonus, Math.pow(calcAcuteAngleBonus(lastAngle), 3)));
                acuteAngleBonus *= Math.min(angleBonus, 125 / curr.strainTime)
                        * Math.pow(Math.sin(Math.PI / 2 * Math.min(1, (100 - curr.strainTime) / 25)), 2)
                        * Math.pow(Math.sin(Math.PI / 2 * (clamp(curr.lazyJumpDistance, 50, 100) - 50) / 50), 2);
            }

            if (Math.max(prevVelocity, currVelocity) != 0) {
                double pv = (last.lazyJumpDistance + last.travelDistance) / last.strainTime;
                double cv = (curr.lazyJumpDistance + curr.travelDistance) / curr.strainTime;
                double distRatio = Math.pow(Math.sin(Math.PI / 2 * Math.abs(pv - cv) / Math.max(pv, cv)), 2);
                double overlapVelocityBuff = Math.min(125 / Math.min(curr.strainTime, last.strainTime), Math.abs(pv - cv));
                velocityChangeBonus = overlapVelocityBuff * distRatio;
                velocityChangeBonus *= Math.pow(Math.min(curr.strainTime, last.strainTime)
                        / Math.max(curr.strainTime, last.strainTime), 2);
            }

            if (last.base.type == Type.SLIDER && last.travelTime > 0) {
                sliderBonus = last.travelDistance / last.travelTime;
            }

            aimStrain += Math.max(acuteAngleBonus * ACUTE_ANGLE_MULTIPLIER,
                    wideAngleBonus * WIDE_ANGLE_MULTIPLIER + velocityChangeBonus * VELOCITY_CHANGE_MULTIPLIER);
            if (withSliders) {
                aimStrain += sliderBonus * SLIDER_MULTIPLIER;
            }
            return aimStrain;
        }

        private static double calcWideAngleBonus(double angle) {
            return Math.pow(Math.sin(3.0 / 4 * (clamp(angle, Math.PI / 6, 5 * Math.PI / 6) - Math.PI / 6)), 2);
        }

        private static double calcAcuteAngleBonus(double angle) {
            return 1 - calcWideAngleBonus(angle);
        }
    }

    // ── Speed ──

    static final class Speed {
        static final double SINGLE_SPACING_THRESHOLD = 125.0;
        static final double MIN_SPEED_BONUS = 75.0; // ≈200 BPM 1/4
        static final double SPEED_BALANCING_FACTOR = 40.0;

        static double evaluate(OsuDifficultyObject curr) {
            if (curr.base.type == Type.SPINNER) {
                return 0;
            }
            OsuDifficultyObject last = curr.prev;
            double strainTime = curr.strainTime;
            double travelDistance = last != null ? last.travelDistance : 0;
            double distance = Math.min(SINGLE_SPACING_THRESHOLD, travelDistance + curr.minimumJumpDistance);

            double speedBonus = 1.0;
            if (strainTime < MIN_SPEED_BONUS) {
                speedBonus = 1 + 0.75 * Math.pow((MIN_SPEED_BONUS - strainTime) / SPEED_BALANCING_FACTOR, 2);
            }
            return (speedBonus + speedBonus * Math.pow(distance / SINGLE_SPACING_THRESHOLD, 3.5)) / strainTime;
        }
    }

    // ── Rhythm ──
    // Full osu! rhythm evaluator is a windowed complexity sum; approximated as neutral
    // (1.0) for now. Speed strains on rhythmically complex maps are thus slightly low.

    static final class Rhythm {
        static double evaluate(OsuDifficultyObject curr) {
            return 1.0;
        }
    }

    // ── Flashlight (only used under FL) ──

    static final class Flashlight {
        static double evaluate(OsuDifficultyObject curr, double scalingFactor) {
            if (curr.base.type == Type.SPINNER) {
                return 0;
            }
            OsuDifficultyObject last = curr.prev;
            double smallDistNerf = 1.0;
            double cumulativeStrainTime = 0.0;
            double result = 0.0;
            OsuDifficultyObject cur = last;
            int i = 0;
            double scaling = scalingFactor;
            // Look back up to ~10 objects (simplified flashlight memory model).
            while (cur != null && i < 10) {
                if (cur.base.type != Type.SPINNER) {
                    double jump = curr.base.stackedPos.distance(cur.base.stackedPos) * scaling;
                    cumulativeStrainTime += cur.strainTime;
                    result += Math.pow(0.8, i) * jump / cumulativeStrainTime;
                }
                cur = cur.prev;
                i++;
            }
            return Math.pow(smallDistNerf * result, 2.0);
        }
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}

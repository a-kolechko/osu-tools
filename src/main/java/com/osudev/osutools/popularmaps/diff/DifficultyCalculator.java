package com.osudev.osutools.popularmaps.diff;

import com.osudev.osutools.popularmaps.diff.DiffBeatmap.DiffObject;
import com.osudev.osutools.popularmaps.diff.DiffBeatmap.Type;

import java.util.List;

/**
 * Combines the strain skills into osu!standard star rating + difficulty attributes.
 * Implements the osu!standard star-rating combination.
 */
public final class DifficultyCalculator {

    private static final double DIFFICULTY_MULTIPLIER = 0.0675;
    private static final double PERFORMANCE_BASE_MULTIPLIER = 1.15;

    private DifficultyCalculator() {
    }

    public static DifficultyAttributes calculate(DiffBeatmap m, int modBits) {
        DiffMods mods = new DiffMods(modBits);
        Preprocessor.Result pre = Preprocessor.process(m, mods);
        List<OsuDifficultyObject> objs = pre.objects();

        Skills.Aim aim = new Skills.Aim(mods.clockRate, true);
        Skills.Aim aimNoSliders = new Skills.Aim(mods.clockRate, false);
        Skills.Speed speed = new Skills.Speed(mods.clockRate);
        Skills.Flashlight flashlight = mods.fl ? new Skills.Flashlight(mods.clockRate, pre.radius()) : null;

        for (OsuDifficultyObject o : objs) {
            aim.process(o);
            aimNoSliders.process(o);
            speed.process(o);
            if (flashlight != null) {
                flashlight.process(o);
            }
        }

        double aimRating = Math.sqrt(aim.difficultyValue()) * DIFFICULTY_MULTIPLIER;
        double aimRatingNoSliders = Math.sqrt(aimNoSliders.difficultyValue()) * DIFFICULTY_MULTIPLIER;
        double speedRating = Math.sqrt(speed.difficultyValue()) * DIFFICULTY_MULTIPLIER;
        double flashlightRating = flashlight != null
                ? Math.sqrt(flashlight.difficultyValue()) * DIFFICULTY_MULTIPLIER : 0.0;

        double sliderFactor = aimRating > 0 ? aimRatingNoSliders / aimRating : 1.0;

        double baseAim = difficultyToPerformance(aimRating);
        double baseSpeed = difficultyToPerformance(speedRating);
        double baseFlashlight = Math.pow(flashlightRating, 2.0) * 25.0;

        double basePerformance = Math.pow(
                Math.pow(baseAim, 1.1) + Math.pow(baseSpeed, 1.1) + Math.pow(baseFlashlight, 1.1),
                1.0 / 1.1);

        double star = basePerformance > 1e-5
                ? Math.cbrt(PERFORMANCE_BASE_MULTIPLIER) * 0.0265
                    * (Math.cbrt(100000.0 / Math.pow(2.0, 1.0 / 1.1) * basePerformance) + 4.0)
                : 0.0;

        int circles = 0, sliders = 0, spinners = 0, maxCombo = 0;
        for (DiffObject o : m.objects) {
            switch (o.type) {
                case CIRCLE -> { circles++; maxCombo++; }
                case SLIDER -> { sliders++; maxCombo += 1 + o.nested.size(); }
                case SPINNER -> { spinners++; maxCombo++; }
            }
        }

        return new DifficultyAttributes(star, aimRating, speedRating, flashlightRating, sliderFactor,
                speed.relevantNoteCount(), aim.countTopWeightedStrains(), speed.countTopWeightedStrains(),
                pre.ar(), pre.od(), mods.clockRate, circles, sliders, spinners, maxCombo);
    }

    private static double difficultyToPerformance(double rating) {
        return Math.pow(5.0 * Math.max(1.0, rating / DIFFICULTY_MULTIPLIER) - 4.0, 3.0) / 100000.0;
    }
}

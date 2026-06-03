package com.osudev.osutools.popularmaps.diff;

/** osu!standard difficulty attributes consumed by the pp calculator. */
public record DifficultyAttributes(
        double starRating,
        double aim,
        double speed,
        double flashlight,
        double sliderFactor,
        double speedNoteCount,
        double aimDifficultStrainCount,
        double speedDifficultStrainCount,
        double ar,
        double od,
        double clockRate,
        int hitCircleCount,
        int sliderCount,
        int spinnerCount,
        int maxCombo) {

    public int totalHits() {
        return hitCircleCount + sliderCount + spinnerCount;
    }
}

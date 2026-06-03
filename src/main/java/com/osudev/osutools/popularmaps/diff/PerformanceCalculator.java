package com.osudev.osutools.popularmaps.diff;

/**
 * osu!standard pp for a given accuracy at full combo, no misses. Best-effort
 * implementation of osu!'s standard pp, focused on the inputs the pp-index uses
 * (99% FC). Combo scaling and miss penalties are 1 at FC.
 */
public final class PerformanceCalculator {

    private static final double DIFFICULTY_MULTIPLIER = 0.0675;
    private static final double PERFORMANCE_BASE_MULTIPLIER = 1.15;

    private PerformanceCalculator() {
    }

    /** @param accuracyPercent e.g. 99.0 */
    public static double calculate(DifficultyAttributes a, int modBits, double accuracyPercent) {
        DiffMods mods = new DiffMods(modBits);
        int totalHits = a.totalHits();
        if (totalHits == 0) {
            return 0;
        }

        // Generate a 99% FC state: no misses, no 50s, derive 100s from target accuracy.
        double targetAcc = accuracyPercent / 100.0;
        int n100 = (int) Math.round((1 - targetAcc) * totalHits * 1.5);
        n100 = Math.max(0, Math.min(totalHits, n100));
        int n50 = 0;
        int nMiss = 0;
        int n300 = totalHits - n100 - n50 - nMiss;
        double accuracy = (300.0 * n300 + 100.0 * n100 + 50.0 * n50) / (300.0 * totalHits);

        double lengthBonus = 0.95 + 0.4 * Math.min(1.0, totalHits / 2000.0)
                + (totalHits > 2000 ? Math.log10(totalHits / 2000.0) * 0.5 : 0.0);

        double multiplier = PERFORMANCE_BASE_MULTIPLIER;

        double aimValue = computeAim(a, mods, lengthBonus);
        double speedValue = computeSpeed(a, mods, lengthBonus, totalHits, n300, n100, n50, accuracy);
        double accuracyValue = computeAccuracy(a, mods, n300, n100, n50);
        double flashlightValue = mods.fl ? computeFlashlight(a, lengthBonus) : 0.0;

        return Math.pow(
                Math.pow(aimValue, 1.1) + Math.pow(speedValue, 1.1)
                        + Math.pow(accuracyValue, 1.1) + Math.pow(flashlightValue, 1.1),
                1.0 / 1.1) * multiplier;
    }

    private static double difficultyToPerformance(double rating) {
        return Math.pow(5.0 * Math.max(1.0, rating / DIFFICULTY_MULTIPLIER) - 4.0, 3.0) / 100000.0;
    }

    private static double computeAim(DifficultyAttributes a, DiffMods mods, double lengthBonus) {
        double v = difficultyToPerformance(a.aim()) * lengthBonus;

        double arFactor = 0;
        if (a.ar() > 10.33) {
            arFactor = 0.3 * (a.ar() - 10.33);
        } else if (a.ar() < 8.0) {
            arFactor = 0.05 * (8.0 - a.ar());
        }
        v *= 1 + arFactor * lengthBonus;
        if (mods.hd) {
            v *= 1 + 0.04 * (12.0 - a.ar());
        }
        // slider nerf factor is 1 at full combo (no slider ends dropped), so omitted.
        v *= 0.98 + Math.pow(a.od(), 2) / 2500.0;
        return v;
    }

    private static double computeSpeed(DifficultyAttributes a, DiffMods mods, double lengthBonus,
                                       int totalHits, int n300, int n100, int n50, double accuracy) {
        double v = difficultyToPerformance(a.speed()) * lengthBonus;

        double arFactor = a.ar() > 10.33 ? 0.3 * (a.ar() - 10.33) : 0.0;
        v *= 1 + arFactor * lengthBonus;
        if (mods.hd) {
            v *= 1 + 0.04 * (12.0 - a.ar());
        }

        // relevant accuracy over the "speed notes"
        double relevantTotalDiff = totalHits - a.speedNoteCount();
        double relGreat = Math.max(0, n300 - relevantTotalDiff);
        double relOk = Math.max(0, n100 - Math.max(0, relevantTotalDiff - n300));
        double relMeh = Math.max(0, n50 - Math.max(0, relevantTotalDiff - n300 - n100));
        double relTotal = relGreat + relOk + relMeh;
        double relevantAccuracy = relTotal > 0 ? (relGreat * 6 + relOk * 2 + relMeh) / (relTotal * 6) : 0;

        v *= (0.95 + Math.pow(a.od(), 2) / 750.0)
                * Math.pow((accuracy + relevantAccuracy) / 2.0, (14.5 - a.od()) / 2.0);
        return v;
    }

    private static double computeAccuracy(DifficultyAttributes a, DiffMods mods, int n300, int n100, int n50) {
        int amount = a.hitCircleCount() + a.sliderCount(); // lazer judges slider heads too
        if (amount <= 0) {
            return 0;
        }
        int total = a.totalHits();
        double betterAccuracy = ((n300 - (total - amount)) * 6.0 + n100 * 2.0 + n50) / (amount * 6.0);
        if (betterAccuracy < 0) {
            return 0;
        }
        double v = Math.pow(1.52163, a.od()) * Math.pow(betterAccuracy, 24.0) * 2.83;
        v *= Math.min(1.15, Math.pow(amount / 1000.0, 0.3));
        if (mods.hd) {
            v *= 1.08;
        }
        if (mods.fl) {
            v *= 1.02;
        }
        return v;
    }

    private static double computeFlashlight(DifficultyAttributes a, double lengthBonus) {
        double v = Math.pow(a.flashlight(), 2.0) * 25.0;
        v *= 0.7 + 0.1 * Math.min(1.0, a.totalHits() / 200.0)
                + (a.totalHits() > 200 ? 0.2 * Math.min(1.0, (a.totalHits() - 200) / 200.0) : 0.0);
        return v;
    }
}

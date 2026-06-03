package com.osudev.osutools.popularmaps.diff;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * osu! strain skills (aim / speed / flashlight): strain peaks per 400ms section and
 * the reduced-section difficulty value.
 */
public final class Skills {

    private static final double SECTION_LENGTH = 400.0;
    private static final double REDUCED_STRAIN_BASELINE = 0.75;
    private static final double DECAY_WEIGHT = 0.9;

    private Skills() {
    }

    public abstract static class StrainSkill {
        final double clockRate;
        final double decayBase;
        final double skillMult;
        final int reducedSectionCount;

        double currentStrain = 0;
        double currentSectionPeak = 0;
        double currentSectionEnd = 0;
        boolean started = false;
        double prevTime = 0;
        final List<Double> strainPeaks = new ArrayList<>();
        final List<Double> objectStrains = new ArrayList<>();

        StrainSkill(double clockRate, double decayBase, double skillMult, int reducedSectionCount) {
            this.clockRate = clockRate;
            this.decayBase = decayBase;
            this.skillMult = skillMult;
            this.reducedSectionCount = reducedSectionCount;
        }

        double strainDecay(double ms) {
            return Math.pow(decayBase, ms / 1000.0);
        }

        public void process(OsuDifficultyObject o) {
            double t = o.base.startTime / clockRate;
            if (!started) {
                currentSectionEnd = Math.ceil(t / SECTION_LENGTH) * SECTION_LENGTH;
                started = true;
            }
            while (t > currentSectionEnd) {
                strainPeaks.add(currentSectionPeak);
                currentSectionPeak = calcInitialStrain(currentSectionEnd);
                currentSectionEnd += SECTION_LENGTH;
            }
            double strain = strainValueAt(o);
            currentSectionPeak = Math.max(strain, currentSectionPeak);
            prevTime = t;
        }

        abstract double strainValueAt(OsuDifficultyObject o);

        abstract double calcInitialStrain(double time);

        List<Double> currentPeaks() {
            List<Double> peaks = new ArrayList<>(strainPeaks);
            peaks.add(currentSectionPeak);
            return peaks;
        }

        public double difficultyValue() {
            List<Double> peaks = new ArrayList<>();
            for (double p : currentPeaks()) {
                if (p > 0) {
                    peaks.add(p);
                }
            }
            peaks.sort(Comparator.reverseOrder());
            int reduced = Math.min(peaks.size(), reducedSectionCount);
            for (int i = 0; i < reduced; i++) {
                double clamped = Math.max(0, Math.min(1, (double) i / reducedSectionCount));
                double scale = Math.log10(lerp(1.0, 10.0, clamped));
                peaks.set(i, peaks.get(i) * lerp(REDUCED_STRAIN_BASELINE, 1.0, scale));
            }
            peaks.sort(Comparator.reverseOrder());
            double difficulty = 0, weight = 1;
            for (double p : peaks) {
                difficulty += p * weight;
                weight *= DECAY_WEIGHT;
            }
            return difficulty;
        }

        /** Number of strains "close to the top" (used by pp for miss/length scaling). */
        public double countTopWeightedStrains() {
            if (objectStrains.isEmpty()) {
                return 0;
            }
            double consistentTopStrain = difficultyValue() / 10.0;
            if (consistentTopStrain == 0) {
                return objectStrains.size();
            }
            double sum = 0;
            for (double s : objectStrains) {
                sum += 1.0 / (1.0 + Math.exp(-(s / consistentTopStrain * 4.0 - 3.0)));
            }
            return sum;
        }

        static double lerp(double a, double b, double t) {
            return a + (b - a) * t;
        }
    }

    public static final class Aim extends StrainSkill {
        private final boolean withSliders;

        public Aim(double clockRate, boolean withSliders) {
            super(clockRate, 0.15, 26.0, 10);
            this.withSliders = withSliders;
        }

        @Override
        double strainValueAt(OsuDifficultyObject o) {
            currentStrain *= strainDecay(o.deltaTime);
            currentStrain += Evaluators.Aim.evaluate(o, withSliders) * skillMult;
            objectStrains.add(currentStrain);
            return currentStrain;
        }

        @Override
        double calcInitialStrain(double time) {
            return currentStrain * strainDecay(time - prevTime);
        }
    }

    public static final class Speed extends StrainSkill {
        private double currentRhythm = 0;

        public Speed(double clockRate) {
            super(clockRate, 0.3, 1.47, 5);
        }

        @Override
        double strainValueAt(OsuDifficultyObject o) {
            currentStrain *= strainDecay(o.strainTime);
            currentStrain += Evaluators.Speed.evaluate(o) * skillMult;
            currentRhythm = Evaluators.Rhythm.evaluate(o);
            double total = currentStrain * currentRhythm;
            objectStrains.add(total);
            return total;
        }

        @Override
        double calcInitialStrain(double time) {
            return currentStrain * currentRhythm * strainDecay(time - prevTime);
        }

        public double relevantNoteCount() {
            if (objectStrains.isEmpty()) {
                return 0;
            }
            double max = 0;
            for (double s : objectStrains) {
                max = Math.max(max, s);
            }
            if (max == 0) {
                return 0;
            }
            double sum = 0;
            for (double s : objectStrains) {
                sum += 1.0 / (1.0 + Math.exp(-(s / max * 12.0 - 6.0)));
            }
            return sum;
        }
    }

    public static final class Flashlight extends StrainSkill {
        private final double scalingFactor;

        public Flashlight(double clockRate, double radius) {
            super(clockRate, 0.15, 0.052, 0);
            this.scalingFactor = 50.0 / radius;
        }

        @Override
        double strainValueAt(OsuDifficultyObject o) {
            currentStrain *= strainDecay(o.strainTime);
            currentStrain += Evaluators.Flashlight.evaluate(o, scalingFactor) * skillMult;
            return currentStrain;
        }

        @Override
        double calcInitialStrain(double time) {
            return currentStrain * strainDecay(time - prevTime);
        }

        @Override
        public double difficultyValue() {
            double sum = 0;
            for (double p : currentPeaks()) {
                sum += p; // flashlight: plain peak sum (decay weight 1.0, no reduction)
            }
            return sum;
        }
    }
}

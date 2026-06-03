package com.osudev.osutools.popularmaps.diff;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Facade producing the values the pp-index command needs for one .osu file:
 * star rating, 99%-FC pp, bpm, ar, cs.
 */
public final class OsuDifficulty {

    private OsuDifficulty() {
    }

    public record Result(double star, double pp, double bpm, double ar, double cs) {
    }

    /** Legacy mod string ("DT", "HDDT", "NM") → osu! stable mod bits. */
    public static int modsToBits(String s) {
        String u = s == null ? "" : s.toUpperCase();
        int bits = 0;
        if (u.contains("EZ")) bits |= 1 << 1;
        if (u.contains("HD")) bits |= 1 << 3;
        if (u.contains("HR")) bits |= 1 << 4;
        if (u.contains("HT")) bits |= 1 << 8;
        if (u.contains("DT")) bits |= 1 << 6;
        if (u.contains("NC")) bits |= (1 << 6) | (1 << 9);
        if (u.contains("FL")) bits |= 1 << 10;
        return bits;
    }

    public static Result compute(Path osuFile, int modBits) throws IOException {
        DiffBeatmap m = DiffBeatmap.parse(osuFile);
        if (m.mode != 0) {
            throw new IOException("not an osu!standard beatmap");
        }
        DifficultyAttributes attrs = DifficultyCalculator.calculate(m, modBits);
        double pp = PerformanceCalculator.calculate(attrs, modBits, 99.0);
        return new Result(attrs.starRating(), pp, m.mainBpm, m.ar, m.cs);
    }
}

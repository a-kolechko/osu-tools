package com.osudev.osutools.popularmaps.service;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Mod-string handling and difficulty-attribute mod adjustments, used when
 * aggregating beatmap popularity by mods.
 */
public final class Mods {

    private static final Set<String> IGNORED = Set.of("HD", "SD", "PF", "SO", "NF");

    private Mods() {
    }

    /**
     * Canonical mods key for grouping: NC→DT, drop {@link #IGNORED} mods, sort +
     * dedupe, join with '+'. Empty → "NM".
     */
    public static String key(List<String> mods) {
        TreeSet<String> acronyms = new TreeSet<>();
        for (String m : mods) {
            String a = "NC".equals(m) ? "DT" : m;
            if (!IGNORED.contains(a)) {
                acronyms.add(a);
            }
        }
        return acronyms.isEmpty() ? "NM" : String.join("+", acronyms);
    }

    public static double applyAr(double ar, String mods) {
        if (mods.contains("HR")) {
            ar = Math.min(ar * 1.4, 10.0);
        } else if (mods.contains("EZ")) {
            ar = ar * 0.5;
        }

        if (mods.contains("DT")) {
            double ms = ar > 5.0 ? 1200.0 - 750.0 * (ar - 5.0) / 5.0 : 1800.0 - 120.0 * ar;
            ms = ms / 1.5;
            double newAr;
            if (ms < 300.0) {
                newAr = 11.0;
            } else if (ms < 1200.0) {
                newAr = ((1200.0 - ms) * 5.0 / 750.0) + 5.0;
            } else {
                newAr = (1800.0 - ms) / 120.0;
            }
            return Math.round(newAr * 100.0) / 100.0;
        } else if (mods.contains("HT")) {
            double ms = ar > 5.0 ? 1200.0 - 750.0 * (ar - 5.0) / 5.0 : 1800.0 - 120.0 * ar;
            ms = ms / 0.75;
            double newAr;
            if (ms < 1200.0) {
                newAr = ((1200.0 - ms) * 5.0 / 750.0) + 5.0;
            } else {
                newAr = (1800.0 - ms) / 120.0;
            }
            return Math.round(newAr * 100.0) / 100.0;
        }
        return ar;
    }

    public static double applyBpm(double bpm, String mods) {
        if (mods.contains("DT")) {
            return Math.round(bpm * 1.5);
        } else if (mods.contains("HT")) {
            return Math.round(bpm * 0.75);
        }
        return bpm;
    }

    public static double applyCs(double cs, String mods) {
        if (mods.contains("HR")) {
            return Math.min(cs * 1.3, 10.0);
        } else if (mods.contains("EZ")) {
            return cs * 0.5;
        }
        return cs;
    }
}

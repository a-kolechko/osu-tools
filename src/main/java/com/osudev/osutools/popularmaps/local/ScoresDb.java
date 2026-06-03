package com.osudev.osutools.popularmaps.local;

import com.osudev.osutools.popularmaps.model.LocalScore;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Parsers for local score databases: osu! stable {@code scores.db} and McOsu's
 * custom {@code scores.db}. Both return md5 → scores.
 */
public final class ScoresDb {

    // osu! stable mod bitflags
    private static final int MOD_NONE = 0;
    private static final int MOD_NO_FAIL = 1;
    private static final int MOD_EASY = 1 << 1;
    private static final int MOD_TOUCH_DEVICE = 1 << 2;
    private static final int MOD_HIDDEN = 1 << 3;
    private static final int MOD_HARD_ROCK = 1 << 4;
    private static final int MOD_SUDDEN_DEATH = 1 << 5;
    private static final int MOD_DOUBLE_TIME = 1 << 6;
    private static final int MOD_RELAX = 1 << 7;
    private static final int MOD_HALF_TIME = 1 << 8;
    private static final int MOD_NIGHTCORE = 1 << 9;
    private static final int MOD_FLASHLIGHT = 1 << 10;
    private static final int MOD_SPUN_OUT = 1 << 12;
    private static final int MOD_AUTOPILOT = 1 << 13;
    private static final int MOD_PERFECT = 1 << 14;
    private static final int MOD_SCORE_V2 = 1 << 29;
    private static final int MOD_TARGET = 1 << 23;

    private ScoresDb() {
    }

    static String modsToString(int mods) {
        if (mods == MOD_NONE) {
            return "NM";
        }
        StringBuilder sb = new StringBuilder();
        if ((mods & MOD_NO_FAIL) != 0) sb.append("NF");
        if ((mods & MOD_EASY) != 0) sb.append("EZ");
        if ((mods & MOD_TOUCH_DEVICE) != 0) sb.append("TD");
        if ((mods & MOD_HIDDEN) != 0) sb.append("HD");
        if ((mods & MOD_HARD_ROCK) != 0) sb.append("HR");
        if ((mods & MOD_SUDDEN_DEATH) != 0) sb.append("SD");
        if ((mods & MOD_DOUBLE_TIME) != 0) sb.append("DT");
        if ((mods & MOD_RELAX) != 0) sb.append("RX");
        if ((mods & MOD_HALF_TIME) != 0) sb.append("HT");
        if ((mods & MOD_NIGHTCORE) != 0) sb.append("NC");
        if ((mods & MOD_FLASHLIGHT) != 0) sb.append("FL");
        if ((mods & MOD_SPUN_OUT) != 0) sb.append("SO");
        if ((mods & MOD_AUTOPILOT) != 0) sb.append("AP");
        if ((mods & MOD_PERFECT) != 0) sb.append("PF");
        if ((mods & MOD_SCORE_V2) != 0) sb.append("V2");
        return sb.isEmpty() ? "NM" : sb.toString();
    }

    private static double calcAccuracy(int n300, int n100, int n50, int nmiss) {
        double total = n300 + n100 + n50 + nmiss;
        if (total == 0.0) {
            return 0.0;
        }
        return (n300 * 300.0 + n100 * 100.0 + n50 * 50.0) / (total * 300.0);
    }

    private static byte[] read(Path path) {
        try {
            return Files.readAllBytes(path);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read scores db at " + path, e);
        }
    }

    /** osu! stable scores.db (osu!standard scores only). */
    public static Map<String, List<LocalScore>> parseOsu(Path path) {
        OsuBinaryReader r = new OsuBinaryReader(read(path));
        r.readU32();                        // version
        int numBeatmaps = r.readI32();

        Map<String, List<LocalScore>> map = new HashMap<>();
        for (int b = 0; b < numBeatmaps; b++) {
            String md5 = r.readString();
            int numScores = r.readI32();
            for (int s = 0; s < numScores; s++) {
                int gamemode = r.readU8();
                int scoreVersion = r.readI32();
                r.readString();             // beatmap hash
                String playerName = r.readString();
                r.readString();             // replay hash

                int n300 = r.readU16();
                int n100 = r.readU16();
                int n50 = r.readU16();
                r.readU16();                // gekis
                r.readU16();                // katus
                int nmiss = r.readU16();

                long score = r.readI32() & 0xFFFFFFFFL;
                int maxCombo = r.readU16();
                r.readBool();               // perfect
                int mods = (int) r.readU32();
                r.readString();             // hp graph
                r.readI64();                // timestamp ticks
                r.readByteArray();          // compressed replay

                if (scoreVersion >= 20131110) {
                    r.readI64();            // online score id
                } else if (scoreVersion >= 20121008) {
                    r.readI32();
                }
                if ((mods & MOD_TARGET) != 0) {
                    r.readF64();            // total accuracy
                }

                if (gamemode == 0) {
                    add(map, md5, build("osu", playerName, score, maxCombo, n300, n100, n50, nmiss,
                            modsToString(mods), null));
                }
            }
        }
        return map;
    }

    /** McOsu scores.db (custom format). */
    public static Map<String, List<LocalScore>> parseMcOsu(Path path) {
        OsuBinaryReader r = new OsuBinaryReader(read(path));
        int dbVersion = r.readI32();
        int numBeatmaps = r.readI32();
        int hackImportedFlag = 0xA9;

        Map<String, List<LocalScore>> map = new HashMap<>();
        for (int b = 0; b < numBeatmaps; b++) {
            String md5 = r.readString();
            int numScores = r.readI32();
            if (md5.length() != 32) {
                // md5 must be 32 chars; otherwise the block length is unknown and we
                // cannot safely continue, so skip this beatmap.
                continue;
            }
            for (int s = 0; s < numScores; s++) {
                int gamemodeByte = r.readU8();
                int scoreVersion = r.readI32();

                if (dbVersion == 20210103 && scoreVersion > 20190103) {
                    r.readBool();           // is_imported_legacy
                }
                // (dbVersion > 20210103 && scoreVersion > 20190103) packs the flag into gamemodeByte

                r.readU64();                // unix timestamp
                String playerName = r.readString();

                int n300 = r.readU16();
                int n100 = r.readU16();
                int n50 = r.readU16();
                r.readU16();                // gekis
                r.readU16();                // katus
                int nmiss = r.readU16();

                long score = r.readU64();
                int maxCombo = r.readU16();
                int modsLegacy = (int) r.readU32();

                r.readU16();                // slider breaks
                float pp = r.readF32();
                r.readF32();                // unstable rate
                r.readF32();                // hit error avg min
                r.readF32();                // hit error avg max
                r.readF32();                // stars tom total
                r.readF32();                // stars tom aim
                r.readF32();                // stars tom speed
                r.readF32();                // speed multiplier
                r.readF32();                // cs
                r.readF32();                // ar
                r.readF32();                // od
                r.readF32();                // hp

                if (scoreVersion > 20180722) {
                    r.readI32();            // max possible combo
                    r.readI32();            // num hit objects
                    r.readI32();            // num circles
                }
                r.readString();             // experimental mods

                boolean dominatedByHack = dbVersion > 20210103 && scoreVersion > 20190103;
                if (gamemodeByte == 0x0 || dominatedByHack) {
                    Double ppVal = pp > 0.0 ? (double) pp : null;
                    add(map, md5, build("mcosu", playerName, score, maxCombo, n300, n100, n50, nmiss,
                            modsToString(modsLegacy), ppVal));
                }
            }
        }
        return map;
    }

    private static LocalScore build(String source, String player, long score, int maxCombo,
                                    int n300, int n100, int n50, int nmiss, String mods, Double pp) {
        LocalScore ls = new LocalScore();
        ls.source = source;
        ls.playerName = player;
        ls.score = score;
        ls.maxCombo = maxCombo;
        ls.num300s = n300;
        ls.num100s = n100;
        ls.num50s = n50;
        ls.numMisses = nmiss;
        ls.mods = mods;
        ls.accuracy = calcAccuracy(n300, n100, n50, nmiss);
        ls.pp = pp;
        return ls;
    }

    private static void add(Map<String, List<LocalScore>> map, String md5, LocalScore score) {
        map.computeIfAbsent(md5, k -> new ArrayList<>()).add(score);
    }
}

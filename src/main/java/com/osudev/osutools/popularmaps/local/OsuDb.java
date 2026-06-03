package com.osudev.osutools.popularmaps.local;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Parser for osu!'s {@code osu!.db}. Single pass that captures every field the
 * popular-maps commands need; the derived views (ids / paths / md5→id) match the
 * local-DB commands (missing / enrich / analyze).
 */
public final class OsuDb {

    private OsuDb() {
    }

    /** One beatmap row. {@code stdStars} is the nomod std star rating (mod bits 0), if present. */
    public record BeatmapDbInfo(
            long beatmapId,
            int beatmapsetId,
            String md5,
            String folder,
            String osuFilename,
            String title,
            String version,
            int mode,
            Double stdStars) {
    }

    public static List<BeatmapDbInfo> parse(Path path) {
        byte[] data;
        try {
            data = Files.readAllBytes(path);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read osu!.db at " + path, e);
        }
        OsuBinaryReader r = new OsuBinaryReader(data);

        long version = r.readU32();
        r.readU32();          // folder count
        r.readU8();           // account unlocked (bool)
        r.readI64();          // unlock date
        r.readString();       // player name
        int numBeatmaps = r.readI32();

        List<BeatmapDbInfo> entries = new ArrayList<>(Math.max(0, numBeatmaps));
        for (int i = 0; i < numBeatmaps; i++) {
            if (version < 20191106) {
                r.readI32();  // entry size
            }
            r.readString();                 // artist ascii
            r.readString();                 // artist unicode
            String titleAscii = r.readString();
            String titleUnicode = r.readString();
            r.readString();                 // creator
            String difficultyName = r.readString();
            r.readString();                 // audio filename
            String md5 = r.readString();
            String osuFilename = r.readString();
            r.skip(1 + 2 + 2 + 2 + 8);      // status + hitcircles + sliders + spinners + last_modified

            r.skip(version < 20140609 ? 4 : 16); // ar, cs, hp, od
            r.skip(8);                      // slider velocity

            Double stdStars = null;
            if (version >= 20140609) {
                for (int modeIdx = 0; modeIdx < 4; modeIdx++) {
                    int count = r.readI32();
                    for (int j = 0; j < count; j++) {
                        r.readU8();             // 0x08 int key tag
                        int modBits = r.readI32();
                        int valTag = r.readU8();
                        double val;
                        if (valTag == 0x0C) {
                            val = r.readF32();
                        } else if (valTag == 0x0D) {
                            val = r.readF64();
                        } else {
                            throw new IllegalStateException(String.format(
                                    "unexpected star rating value tag: 0x%02x at pos %d", valTag, r.position() - 1));
                        }
                        if (modeIdx == 0 && modBits == 0 && stdStars == null) {
                            stdStars = val;
                        }
                    }
                }
            }

            r.skip(4 + 4 + 4);              // drain + total + preview time
            int tpCount = r.readI32();
            r.skip(tpCount * 17);          // timing points

            long beatmapId = r.readI32();
            int beatmapsetId = r.readI32();
            r.skip(4);                      // thread id
            r.skip(4);                      // grades
            r.skip(2);                      // local offset
            r.skip(4);                      // stack leniency
            int mode = r.readU8();

            r.readString();                 // song source
            r.readString();                 // song tags
            r.skip(2);                      // online offset
            r.readString();                 // title font
            r.skip(1 + 8 + 1);              // unplayed + last_played + is_osz2
            String folder = r.readString();
            r.skip(8);                      // last online check
            r.skip(5);                      // ignore flags
            if (version < 20140609) {
                r.skip(2);                  // mysterious short
            }
            r.skip(4 + 1);                 // mysterious last modified + mania scroll speed

            String title = !titleUnicode.isEmpty() ? titleUnicode : titleAscii;
            entries.add(new BeatmapDbInfo(beatmapId, beatmapsetId, md5, folder, osuFilename,
                    title, difficultyName, mode, stdStars));
        }
        return entries;
    }

    /** All ranked beatmap ids present locally (beatmap_id > 0). */
    public static Set<Long> beatmapIds(List<BeatmapDbInfo> entries) {
        Set<Long> ids = new HashSet<>();
        for (BeatmapDbInfo e : entries) {
            if (e.beatmapId() > 0) {
                ids.add(e.beatmapId());
            }
        }
        return ids;
    }

    /** beatmap_id → info, for entries with a usable folder + .osu filename. */
    public static Map<Long, BeatmapDbInfo> pathsById(List<BeatmapDbInfo> entries) {
        Map<Long, BeatmapDbInfo> map = new HashMap<>();
        for (BeatmapDbInfo e : entries) {
            if (e.beatmapId() > 0 && !e.folder().isEmpty() && !e.osuFilename().isEmpty()) {
                map.putIfAbsent(e.beatmapId(), e);
            }
        }
        return map;
    }

    /** md5 hash → beatmap_id, for entries with a 32-char hash. */
    public static Map<String, Long> md5ToBeatmapId(List<BeatmapDbInfo> entries) {
        Map<String, Long> map = new HashMap<>();
        for (BeatmapDbInfo e : entries) {
            if (e.beatmapId() > 0 && e.md5().length() == 32) {
                map.put(e.md5(), e.beatmapId());
            }
        }
        return map;
    }
}

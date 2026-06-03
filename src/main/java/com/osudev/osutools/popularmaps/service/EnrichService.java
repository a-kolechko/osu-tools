package com.osudev.osutools.popularmaps.service;

import com.osudev.osutools.jobs.ProgressReporter;
import com.osudev.osutools.popularmaps.local.OsuDb;
import com.osudev.osutools.popularmaps.local.OsuDb.BeatmapDbInfo;
import com.osudev.osutools.popularmaps.local.ScoresDb;
import com.osudev.osutools.popularmaps.model.BeatmapPopularity;
import com.osudev.osutools.popularmaps.model.LocalScore;
import com.osudev.osutools.workspace.Artifact;
import com.osudev.osutools.workspace.ArtifactType;
import com.osudev.osutools.workspace.WorkspaceService;
import org.springframework.stereotype.Service;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Enriches a maps artifact with local scores from osu! stable and/or McOsu
 * scores.db.
 */
@Service
public class EnrichService {

    private final WorkspaceService workspace;

    public EnrichService(WorkspaceService workspace) {
        this.workspace = workspace;
    }

    public String run(String inputArtifactId, String dbPath, String osuScoresPath,
                      String mcosuScoresPath, ProgressReporter progress) {
        progress.log("Parsing osu!.db from " + dbPath + "...");
        Map<String, Long> md5ToId = OsuDb.md5ToBeatmapId(OsuDb.parse(Path.of(dbPath)));
        progress.log("Built MD5->beatmap_id mapping for " + md5ToId.size() + " diffs");

        Map<String, List<LocalScore>> byMd5 = new HashMap<>();
        if (osuScoresPath != null && !osuScoresPath.isBlank()) {
            progress.log("Parsing osu! scores.db from " + osuScoresPath + "...");
            try {
                merge(byMd5, ScoresDb.parseOsu(Path.of(osuScoresPath)));
            } catch (RuntimeException e) {
                progress.log("WARNING: Failed to parse osu! scores.db: " + e.getMessage());
            }
        }
        if (mcosuScoresPath != null && !mcosuScoresPath.isBlank()) {
            progress.log("Parsing McOsu scores.db from " + mcosuScoresPath + "...");
            try {
                merge(byMd5, ScoresDb.parseMcOsu(Path.of(mcosuScoresPath)));
            } catch (RuntimeException e) {
                progress.log("WARNING: Failed to parse McOsu scores.db: " + e.getMessage());
            }
        }

        Map<Long, List<LocalScore>> byId = new HashMap<>();
        for (Map.Entry<String, List<LocalScore>> e : byMd5.entrySet()) {
            Long id = md5ToId.get(e.getKey());
            if (id != null) {
                byId.computeIfAbsent(id, k -> new ArrayList<>()).addAll(e.getValue());
            }
        }
        progress.log("Matched scores for " + byId.size() + " unique beatmap IDs");

        List<BeatmapPopularity> maps = workspace.readList(inputArtifactId, BeatmapPopularity.class);
        progress.setTotal(maps.size());
        int enriched = 0;
        for (BeatmapPopularity bm : maps) {
            // remove(): if a beatmap_id appears under several mod
            // combos, only the first entry receives the local scores.
            List<LocalScore> scores = byId.remove(bm.beatmapId);
            if (scores != null) {
                bm.localScores = scores;
                enriched++;
            }
            progress.increment();
        }
        progress.log(enriched + " of " + maps.size() + " maps have local scores");

        Artifact artifact = workspace.writeJson(ArtifactType.ENRICHED, "enriched.json",
                enriched + " of " + maps.size() + " maps enriched with local scores", "enrich", maps);
        progress.log("Artifact " + artifact.id());
        return artifact.id();
    }

    private static void merge(Map<String, List<LocalScore>> into, Map<String, List<LocalScore>> from) {
        for (Map.Entry<String, List<LocalScore>> e : from.entrySet()) {
            into.computeIfAbsent(e.getKey(), k -> new ArrayList<>()).addAll(e.getValue());
        }
    }
}

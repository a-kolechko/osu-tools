package com.osudev.osutools.popularmaps.service;

import com.osudev.osutools.jobs.ProgressReporter;
import com.osudev.osutools.popularmaps.local.OsuDb;
import com.osudev.osutools.popularmaps.local.OsuDb.BeatmapDbInfo;
import com.osudev.osutools.popularmaps.model.BeatmapPopularity;
import com.osudev.osutools.workspace.Artifact;
import com.osudev.osutools.workspace.ArtifactType;
import com.osudev.osutools.workspace.WorkspaceService;
import org.springframework.stereotype.Service;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/**
 * Finds maps in a popularity/filtered artifact that are NOT present in the local
 * osu!.db.
 */
@Service
public class MissingService {

    private final WorkspaceService workspace;

    public MissingService(WorkspaceService workspace) {
        this.workspace = workspace;
    }

    public String run(String inputArtifactId, String dbPath, ProgressReporter progress) {
        progress.log("Parsing osu!.db from " + dbPath + "...");
        List<BeatmapDbInfo> db = OsuDb.parse(Path.of(dbPath));
        Set<Long> localIds = OsuDb.beatmapIds(db);
        progress.log("Found " + localIds.size() + " unique local beatmaps in osu!.db");

        List<BeatmapPopularity> input = workspace.readList(inputArtifactId, BeatmapPopularity.class);
        progress.setTotal(input.size());
        List<BeatmapPopularity> missing = input.stream()
                .peek(e -> progress.increment())
                .filter(e -> !localIds.contains(e.beatmapId))
                .toList();
        progress.log(missing.size() + " of " + input.size() + " maps are missing locally");

        Artifact artifact = workspace.writeJson(ArtifactType.MISSING, "missing.json",
                missing.size() + " of " + input.size() + " maps missing locally", "missing", missing);
        progress.log("Artifact " + artifact.id());
        return artifact.id();
    }
}

package com.osudev.osutools.popularmaps.service;

import com.osudev.osutools.common.OsuApiSupport;
import com.osudev.osutools.popularmaps.api.UserMapScoreDtos.AllScoresResponse;
import com.osudev.osutools.popularmaps.api.UserMapScoreDtos.RawScore;
import com.osudev.osutools.popularmaps.model.OutputScore;
import com.osudev.osutools.workspace.Artifact;
import com.osudev.osutools.workspace.ArtifactType;
import com.osudev.osutools.workspace.WorkspaceService;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.Comparator;
import java.util.List;

/**
 * Fetches every score a user has set on a beatmap.
 * Fast (single request), so runs synchronously.
 */
@Service
public class UserMapScoresService {

    private static final String BEATMAPS_URL = "https://osu.ppy.sh/api/v2/beatmaps";

    private final OsuApiSupport api;
    private final WorkspaceService workspace;

    public UserMapScoresService(OsuApiSupport api, WorkspaceService workspace) {
        this.api = api;
        this.workspace = workspace;
    }

    public record Result(String artifactId, List<OutputScore> scores) {
    }

    public Result run(long beatmapId, long userId, String mode) {
        UriComponentsBuilder b = UriComponentsBuilder.fromUriString(
                BEATMAPS_URL + "/" + beatmapId + "/scores/users/" + userId + "/all");
        if (mode != null && !mode.isBlank()) {
            b.queryParam("ruleset", mode);
        }
        URI uri = b.encode().build().toUri();

        AllScoresResponse resp = api.get(uri, AllScoresResponse.class);
        List<RawScore> raw = resp != null && resp.scores() != null ? resp.scores() : List.of();

        List<OutputScore> scores = raw.stream()
                .map(s -> new OutputScore(
                        s.id(), s.rank(), s.pp(), s.accuracy(), s.maxCombo(),
                        s.totalScore() != null ? s.totalScore() : s.score(),
                        s.mods() != null ? s.mods() : List.of(),
                        s.passed(), s.createdAt()))
                // Highest pp first; scores without pp sink to the bottom.
                .sorted(Comparator.comparingDouble(
                        (OutputScore s) -> s.pp() != null ? s.pp() : Double.NEGATIVE_INFINITY).reversed())
                .toList();

        Artifact artifact = workspace.writeJson(ArtifactType.USER_MAP_SCORES, "user_map_scores.json",
                "user " + userId + " on beatmap " + beatmapId + " → " + scores.size() + " score(s)",
                "user-map-scores", scores);
        return new Result(artifact.id(), scores);
    }
}

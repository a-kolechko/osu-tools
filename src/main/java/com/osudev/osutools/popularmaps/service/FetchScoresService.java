package com.osudev.osutools.popularmaps.service;

import com.osudev.osutools.common.OsuApiSupport;
import com.osudev.osutools.jobs.ProgressReporter;
import com.osudev.osutools.popularmaps.api.ScoreDtos.Score;
import com.osudev.osutools.popularmaps.model.BeatmapPopularity;
import com.osudev.osutools.popularmaps.model.Player;
import com.osudev.osutools.workspace.Artifact;
import com.osudev.osutools.workspace.ArtifactType;
import com.osudev.osutools.workspace.WorkspaceService;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * For each player, fetches their top-100 scores and aggregates beatmap
 * popularity per (beatmap, mods).
 */
@Service
public class FetchScoresService {

    private static final String USER_SCORES_URL = "https://osu.ppy.sh/api/v2/users";

    private final OsuApiSupport api;
    private final WorkspaceService workspace;

    public FetchScoresService(OsuApiSupport api, WorkspaceService workspace) {
        this.api = api;
        this.workspace = workspace;
    }

    private record Key(long beatmapId, String mods) {
    }

    private static final class Entry {
        long beatmapsetId;
        String title;
        String version;
        int playerCount;
        double accuracySum;
        double ar;
        double bpm;
        double cs;
    }

    public String run(String playersArtifactId, ProgressReporter progress) {
        List<Player> players = workspace.readList(playersArtifactId, Player.class);
        progress.setTotal(players.size());
        progress.log("Loaded " + players.size() + " players. Fetching top 100 scores for each...");

        List<Map.Entry<Player, Future<List<Score>>>> futures = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(OsuApiSupport.MAX_CONCURRENT)) {
            for (Player player : players) {
                futures.add(Map.entry(player, pool.submit(() -> fetchUserBestScores(player.id()))));
            }
            Map<Key, Entry> entries = new java.util.HashMap<>();
            for (Map.Entry<Player, Future<List<Score>>> f : futures) {
                Player player = f.getKey();
                try {
                    List<Score> scores = f.getValue().get();
                    for (Score score : scores) {
                        String mk = Mods.key(score.mods() != null ? score.mods() : List.of());
                        Key key = new Key(score.beatmap().id(), mk);
                        Entry entry = entries.computeIfAbsent(key, k -> {
                            Entry e = new Entry();
                            e.beatmapsetId = score.beatmapset().id();
                            e.title = score.beatmapset().title();
                            e.version = score.beatmap().version();
                            double bpm = score.beatmap().bpm() != null ? score.beatmap().bpm() : 0.0;
                            e.ar = Mods.applyAr(score.beatmap().ar(), mk);
                            e.bpm = Mods.applyBpm(bpm, mk);
                            e.cs = Mods.applyCs(score.beatmap().cs(), mk);
                            return e;
                        });
                        entry.playerCount++;
                        entry.accuracySum += score.accuracy();
                    }
                    progress.increment();
                    progress.log(player.username() + ": " + scores.size() + " scores");
                } catch (ExecutionException ex) {
                    progress.increment();
                    progress.log(player.username() + ": ERROR: " + rootMessage(ex));
                }
            }

            List<BeatmapPopularity> popularity = new ArrayList<>(entries.size());
            for (Map.Entry<Key, Entry> e : entries.entrySet()) {
                Entry v = e.getValue();
                BeatmapPopularity bp = new BeatmapPopularity();
                bp.beatmapId = e.getKey().beatmapId();
                bp.beatmapsetId = v.beatmapsetId;
                bp.title = v.title;
                bp.version = v.version;
                bp.mods = e.getKey().mods();
                bp.playerCount = v.playerCount;
                bp.avgAccuracy = Math.round((v.accuracySum / v.playerCount) * 10000.0) / 10000.0;
                bp.ar = v.ar;
                bp.bpm = v.bpm;
                bp.cs = v.cs;
                popularity.add(bp);
            }
            popularity.sort((a, b) -> Integer.compare(b.playerCount, a.playerCount));

            Artifact artifact = workspace.writeJson(ArtifactType.POPULARITY, "beatmap_popularity.json",
                    players.size() + " players → " + popularity.size() + " (beatmap, mods) combos",
                    "fetch-scores", popularity);
            progress.log("Done! " + popularity.size() + " unique (beatmap, mods) combinations. Artifact "
                    + artifact.id());
            return artifact.id();
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("fetch-scores interrupted", ie);
        }
    }

    private List<Score> fetchUserBestScores(long userId) {
        String url = USER_SCORES_URL + "/" + userId + "/scores/best?mode=osu&limit=100";
        Score[] arr = api.get(url, Score[].class);
        return arr != null ? List.of(arr) : List.of();
    }

    private static String rootMessage(Throwable t) {
        Throwable c = t;
        while (c.getCause() != null) {
            c = c.getCause();
        }
        return c.getMessage() != null ? c.getMessage() : c.toString();
    }
}

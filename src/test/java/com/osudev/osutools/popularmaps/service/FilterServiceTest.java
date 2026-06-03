package com.osudev.osutools.popularmaps.service;

import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.osudev.osutools.popularmaps.model.BeatmapPopularity;
import com.osudev.osutools.popularmaps.service.FilterService.FilterParams;
import com.osudev.osutools.popularmaps.service.FilterService.FilterResult;
import com.osudev.osutools.workspace.Artifact;
import com.osudev.osutools.workspace.ArtifactType;
import com.osudev.osutools.workspace.WorkspaceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class FilterServiceTest {

    private WorkspaceService ws;
    private FilterService filter;
    private String inputId;

    @BeforeEach
    void setup(@TempDir Path dir) {
        ws = new WorkspaceService(dir.toString(),
                JsonMapper.builder().addModule(new JavaTimeModule()).build());
        ws.init();
        filter = new FilterService(ws);

        Artifact input = ws.writeJson(ArtifactType.POPULARITY, "pop.json", "test", "fetch-scores",
                List.of(
                        bp(1, "NM", 180, 10, 5.0),
                        bp(2, "DT", 270, 20, 7.0),
                        bp(3, "NM", 120, 30, 3.0)));
        inputId = input.id();
    }

    private static BeatmapPopularity bp(long id, String mods, double bpm, int players, double stars) {
        BeatmapPopularity b = new BeatmapPopularity();
        b.beatmapId = id;
        b.beatmapsetId = id * 10;
        b.title = "map" + id;
        b.version = "diff";
        b.mods = mods;
        b.bpm = bpm;
        b.playerCount = players;
        b.starRating = stars;
        b.avgAccuracy = 0.95;
        return b;
    }

    private List<BeatmapPopularity> filtered(FilterResult r) {
        return ws.readList(r.filteredArtifactId(), BeatmapPopularity.class);
    }

    private FilterParams params(List<String> mods, Double bpmMin, Double starMin, Set<Long> excluded, String sort) {
        return new FilterParams(mods, bpmMin, null, null, null, null, null, starMin, null, sort,
                excluded, false);
    }

    @Test
    void filtersByModsAndSortsByPlayersDesc() {
        FilterResult r = filter.run(inputId, params(List.of("NM"), null, null, Set.of(), "players"));
        assertThat(r.before()).isEqualTo(3);
        assertThat(r.after()).isEqualTo(2);
        assertThat(filtered(r)).extracting(b -> b.beatmapId).containsExactly(3L, 1L); // 30 then 10 players
    }

    @Test
    void filtersByStarMin() {
        FilterResult r = filter.run(inputId, params(List.of("NM"), null, 4.0, Set.of(), "players"));
        assertThat(filtered(r)).extracting(b -> b.beatmapId).containsExactly(1L); // only star 5.0
    }

    @Test
    void filtersByBpmMin() {
        FilterResult r = filter.run(inputId, params(List.of("NM"), 150.0, null, Set.of(), "players"));
        assertThat(filtered(r)).extracting(b -> b.beatmapId).containsExactly(1L); // bpm 180
    }

    @Test
    void honorsExcludedIds() {
        FilterResult r = filter.run(inputId, params(List.of("NM"), null, null, Set.of(1L), "players"));
        assertThat(filtered(r)).extracting(b -> b.beatmapId).containsExactly(3L);
    }

    @Test
    void prettyOutputProducesSecondArtifact() {
        FilterParams p = new FilterParams(List.of("NM"), null, null, null, null, null, null, null, null,
                "players", Set.of(), true);
        FilterResult r = filter.run(inputId, p);
        assertThat(r.prettyArtifactId()).isNotNull();
        assertThat(ws.get(r.prettyArtifactId()).type()).isEqualTo(ArtifactType.PRETTY_TEXT);
    }
}

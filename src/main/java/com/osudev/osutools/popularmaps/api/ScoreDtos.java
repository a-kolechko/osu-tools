package com.osudev.osutools.popularmaps.api;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/** osu! {@code /users/{id}/scores/best} response subset. */
public final class ScoreDtos {

    private ScoreDtos() {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Score(double accuracy, ScoreBeatmap beatmap, ScoreBeatmapset beatmapset, List<String> mods) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ScoreBeatmap(long id, String version, double ar, Double bpm, double cs) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ScoreBeatmapset(long id, String title) {
    }
}

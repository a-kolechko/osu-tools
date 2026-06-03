package com.osudev.osutools.popularmaps.model;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * A user's score on a beatmap, as emitted by the user-map-scores command.
 * Nulls are intentionally included (not omitted) so the emitted
 * field set stays stable.
 */
public record OutputScore(
        @JsonProperty("id") Long id,
        @JsonProperty("rank") String rank,
        @JsonProperty("pp") Double pp,
        @JsonProperty("accuracy") double accuracy,
        @JsonProperty("max_combo") Long maxCombo,
        @JsonProperty("score") Long score,
        @JsonProperty("mods") List<String> mods,
        @JsonProperty("passed") Boolean passed,
        @JsonProperty("created_at") String createdAt) {
}

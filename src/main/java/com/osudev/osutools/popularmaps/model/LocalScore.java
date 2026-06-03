package com.osudev.osutools.popularmaps.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * A locally-stored score (osu! stable or McOsu).
 * Populated by the enrich command; defined
 * now because {@code BeatmapPopularity} references it and the filter pretty-print
 * reads it.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
public final class LocalScore {

    @JsonProperty("source") public String source;
    @JsonProperty("player_name") public String playerName;
    @JsonProperty("score") public long score;
    @JsonProperty("max_combo") public int maxCombo;
    @JsonProperty("num_300s") public int num300s;
    @JsonProperty("num_100s") public int num100s;
    @JsonProperty("num_50s") public int num50s;
    @JsonProperty("num_misses") public int numMisses;
    @JsonProperty("mods") public String mods;
    @JsonProperty("accuracy") public double accuracy;
    @JsonProperty("pp") public Double pp;
}

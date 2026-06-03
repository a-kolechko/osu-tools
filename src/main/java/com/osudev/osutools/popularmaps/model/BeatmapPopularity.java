package com.osudev.osutools.popularmaps.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Per-(beatmap, mods) popularity + analysis record. A mutable class (not a
 * record) because later commands (analyze / pp-index / enrich) enrich entries
 * in place. Optional fields use wrapper types with {@code NON_NULL} so that
 * absent values are omitted from the JSON, keeping a stable schema.
 *
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
public class BeatmapPopularity {

    @JsonProperty("beatmap_id") public long beatmapId;
    @JsonProperty("beatmapset_id") public long beatmapsetId;
    @JsonProperty("title") public String title;
    @JsonProperty("version") public String version;
    @JsonProperty("mods") public String mods;
    @JsonProperty("player_count") public int playerCount;
    @JsonProperty("avg_accuracy") public double avgAccuracy;
    @JsonProperty("ar") public double ar;
    @JsonProperty("bpm") public double bpm;
    @JsonProperty("cs") public double cs;

    @JsonProperty("star_rating") public Double starRating;
    @JsonProperty("ref_pp") public Double refPp;
    @JsonProperty("pp_star") public Double ppStar;
    @JsonProperty("pp_index") public Double ppIndex;

    @JsonProperty("stream_ratio") public Double streamRatio;
    @JsonProperty("longest_stream") public Integer longestStream;
    @JsonProperty("total_circles") public Integer totalCircles;
    @JsonProperty("stream_circles") public Integer streamCircles;
    @JsonProperty("stream_count") public Integer streamCount;
    @JsonProperty("stamina_peak") public Double staminaPeak;
    @JsonProperty("stamina_total") public Double staminaTotal;
    @JsonProperty("tech_score") public Double techScore;
    @JsonProperty("slider_ratio") public Double sliderRatio;
    @JsonProperty("slider_anchors_avg") public Double sliderAnchorsAvg;
    @JsonProperty("slider_slides_avg") public Double sliderSlidesAvg;
    @JsonProperty("rhythm_entropy") public Double rhythmEntropy;
    @JsonProperty("angle_sharpness") public Double angleSharpness;

    @JsonProperty("local_scores") public List<LocalScore> localScores;
}

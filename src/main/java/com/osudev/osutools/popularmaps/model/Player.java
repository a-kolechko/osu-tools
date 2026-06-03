package com.osudev.osutools.popularmaps.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * A ranked player. Field names are set explicitly so {@code players.json}
 * keeps a stable JSON schema across versions. Optional fields are omitted
 * when absent.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record Player(
        @JsonProperty("id") long id,
        @JsonProperty("username") String username,
        @JsonProperty("country_code") String countryCode,
        @JsonProperty("global_rank") long globalRank,
        @JsonProperty("pp") double pp) {
}

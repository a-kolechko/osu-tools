package com.osudev.osutools.popularmaps.api;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/** osu! {@code /rankings/osu/performance} response subset. */
public final class RankingsDtos {

    private RankingsDtos() {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RankingsResponse(List<UserStatistics> ranking) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record UserStatistics(
            @JsonProperty("global_rank") Long globalRank,
            Double pp,
            RankedUser user) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RankedUser(
            long id,
            String username,
            @JsonProperty("country_code") String countryCode) {
    }
}

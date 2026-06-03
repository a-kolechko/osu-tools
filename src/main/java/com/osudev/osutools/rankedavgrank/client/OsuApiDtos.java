package com.osudev.osutools.rankedavgrank.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * DTOs mirroring the subset of the osu! API responses we consume. All marked
 * {@link JsonIgnoreProperties}({@code ignoreUnknown = true}) since the real
 * payloads contain many more fields than we need.
 */
public final class OsuApiDtos {

    private OsuApiDtos() {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TokenResponse(@JsonProperty("access_token") String accessToken) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RoomsResponse(List<Room> rooms, @JsonProperty("cursor_string") String cursorString) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Room(long id, @JsonProperty("ends_at") String endsAt) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record LeaderboardResponse(List<LeaderboardEntry> leaderboard) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record LeaderboardEntry(LeaderboardUser user) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record LeaderboardUser(long id) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record UserResponse(
            String username,
            UserStatistics statistics,
            @JsonProperty("matchmaking_stats") List<MatchmakingStats> matchmakingStats) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record UserStatistics(@JsonProperty("global_rank") Long globalRank) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record MatchmakingStats(
            @JsonProperty("pool_id") long poolId,
            Double rating,
            @JsonProperty("is_rating_provisional") boolean isRatingProvisional) {
    }
}

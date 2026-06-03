package com.osudev.osutools.rankedavgrank.client;

import com.osudev.osutools.rankedavgrank.client.OsuApiDtos.LeaderboardResponse;
import com.osudev.osutools.rankedavgrank.client.OsuApiDtos.RoomsResponse;
import com.osudev.osutools.rankedavgrank.client.OsuApiDtos.UserResponse;
import com.osudev.osutools.common.OsuTokenProvider;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;

/**
 * Thin client over the osu! v2 API. Covers the endpoints used by
 * ranked-avg-rank: ranked-play rooms, room leaderboards, and per-user stats.
 * OAuth is delegated to the shared {@link OsuTokenProvider}.
 */
@Component
public class OsuClient {

    private static final String OSU_API_BASE = "https://osu.ppy.sh/api/v2";
    private static final String OSU_WEB_BASE = "https://osu.ppy.sh";

    private final OsuTokenProvider tokens;
    private final RestClient http = RestClient.create();

    public OsuClient(OsuTokenProvider tokens) {
        this.tokens = tokens;
    }

    private String token() {
        return tokens.token();
    }

    /** One page of a user's ranked-play rooms. {@code cursorString} may be null for the first page. */
    public RoomsResponse getUserRankedRooms(long userId, String cursorString) {
        UriComponentsBuilder builder = UriComponentsBuilder
                .fromUriString(OSU_WEB_BASE + "/users/{userId}/ranked-play")
                .queryParam("is_active", "0")
                .queryParam("limit", "50");
        if (cursorString != null) {
            builder.queryParam("cursor_string", cursorString);
        }
        URI uri = builder.build(userId);

        return http.get()
                .uri(uri)
                .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token())
                .retrieve()
                .body(RoomsResponse.class);
    }

    public LeaderboardResponse getRoomLeaderboard(long roomId) {
        return http.get()
                .uri(OSU_API_BASE + "/rooms/{roomId}/leaderboard", roomId)
                .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token())
                .retrieve()
                .body(LeaderboardResponse.class);
    }

    public UserResponse getUser(long userId) {
        return http.get()
                .uri(OSU_API_BASE + "/users/{userId}/osu", userId)
                .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token())
                .retrieve()
                .body(UserResponse.class);
    }
}

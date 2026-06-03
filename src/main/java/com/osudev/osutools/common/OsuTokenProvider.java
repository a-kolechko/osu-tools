package com.osudev.osutools.common;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

/**
 * Shared osu! OAuth client-credentials token provider. Caches the bearer token
 * and refreshes it on demand. Used by every tool that calls the osu! API.
 */
@Component
public class OsuTokenProvider {

    private static final String OSU_TOKEN_URL = "https://osu.ppy.sh/oauth/token";

    private final OsuProperties properties;
    private final RestClient http = RestClient.create();

    private volatile String token;
    private volatile long tokenExpiresAt;

    public OsuTokenProvider(OsuProperties properties) {
        this.properties = properties;
    }

    /** A valid bearer token, fetching/refreshing if needed. */
    public synchronized String token() {
        long now = System.currentTimeMillis() / 1000;
        if (token != null && now < tokenExpiresAt) {
            return token;
        }
        if (properties.clientId() == null || properties.clientSecret() == null
                || properties.clientId().isBlank() || properties.clientSecret().isBlank()) {
            throw new IllegalStateException(
                    "OSU_CLIENT_ID / OSU_CLIENT_SECRET not set. Register an OAuth app at "
                            + "https://osu.ppy.sh/home/account/edit and provide the credentials.");
        }

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("client_id", properties.clientId());
        form.add("client_secret", properties.clientSecret());
        form.add("grant_type", "client_credentials");
        form.add("scope", "public");

        TokenResponse resp = http.post()
                .uri(OSU_TOKEN_URL)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(TokenResponse.class);

        if (resp == null || resp.accessToken() == null) {
            throw new IllegalStateException("OAuth token request returned no access token");
        }
        token = resp.accessToken();
        // osu! tokens last 24h; refresh a little early.
        tokenExpiresAt = now + 23 * 3600;
        return token;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record TokenResponse(@JsonProperty("access_token") String accessToken) {
    }
}

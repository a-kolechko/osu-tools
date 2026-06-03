package com.osudev.osutools.common;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.URI;

/**
 * Shared helper for authenticated osu! API GET requests, applying a global
 * {@link RateLimiter} (10 req/s)
 * and retrying on HTTP 429 / transient errors (waiting 5s
 * on TOO_MANY_REQUESTS).
 */
@Component
public class OsuApiSupport {

    /** 600 requests/min = 10/s. */
    public static final double RATE_LIMIT_PER_SEC = 10.0;
    /** Max simultaneous in-flight requests for fan-out jobs. */
    public static final int MAX_CONCURRENT = 10;

    private static final int MAX_ATTEMPTS = 5;

    private final OsuTokenProvider tokens;
    private final RestClient http = RestClient.create();
    private final RateLimiter limiter = new RateLimiter(RATE_LIMIT_PER_SEC);

    public OsuApiSupport(OsuTokenProvider tokens) {
        this.tokens = tokens;
    }

    public <T> T get(String url, Class<T> type) {
        return get(URI.create(url), type);
    }

    /** Rate-limited, retrying authenticated GET that deserializes the JSON body. */
    public <T> T get(URI uri, Class<T> type) {
        RestClientException last = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            limiter.acquire();
            try {
                return http.get()
                        .uri(uri)
                        .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.token())
                        .retrieve()
                        .body(type);
            } catch (HttpClientErrorException.TooManyRequests e) {
                last = e;
                sleep(5000);
            } catch (RestClientException e) {
                last = e;
                sleep(1000L * attempt);
            }
        }
        throw new RestClientException("osu! API GET failed after " + MAX_ATTEMPTS + " attempts: " + uri,
                last);
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Interrupted during API retry backoff", e);
        }
    }
}

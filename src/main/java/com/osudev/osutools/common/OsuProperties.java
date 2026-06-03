package com.osudev.osutools.common;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * osu! OAuth credentials. Bound from {@code osu.client-id} / {@code osu.client-secret},
 * which in turn default to the OSU_CLIENT_ID / OSU_CLIENT_SECRET environment variables
 * (see application.yml). Register an app at https://osu.ppy.sh/home/account/edit.
 */
@ConfigurationProperties(prefix = "osu")
public record OsuProperties(String clientId, String clientSecret) {
}

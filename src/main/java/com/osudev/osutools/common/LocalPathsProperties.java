package com.osudev.osutools.common;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Default local osu! file paths used by the popular-maps local-DB commands.
 * Since the server runs on the user's own machine, these are read directly by
 * path (no upload). Each command can override per-run; these are just defaults
 * the UI prefills. Bound from {@code osu.paths.*} (env-overridable).
 */
@ConfigurationProperties(prefix = "osu.paths")
public record LocalPathsProperties(String db, String songs, String osuScores, String mcosuScores) {
}

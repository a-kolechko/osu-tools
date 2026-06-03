package com.osudev.osutools.rankedavgrank.model;

import java.util.List;

/**
 * Full result of a ranked-play opponent analysis, serialized to JSON for the UI.
 */
public record RankedAvgRankResult(
        long userId,
        String periodLabel,
        int matchesPlayed,
        int uniqueOpponents,
        int withGlobalRank,
        int unrankedCount,
        RankStats rankStats,
        RatingStats ratingStats,
        List<OpponentRating> topByRating,
        List<OpponentRank> topByRank) {

    /** Global-rank statistics. Null overall result field if no opponent had a rank. */
    public record RankStats(double average, double median, long best, long worst) {
    }

    /** Ranked-play rating statistics for the relevant pool. May be null if no ratings found. */
    public record RatingStats(Long poolId, int count, double average, double median, double max, double min) {
    }

    public record OpponentRating(String name, double rating, boolean provisional) {
    }

    public record OpponentRank(String name, long rank) {
    }
}

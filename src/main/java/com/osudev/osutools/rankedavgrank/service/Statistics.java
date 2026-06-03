package com.osudev.osutools.rankedavgrank.service;

import com.osudev.osutools.rankedavgrank.model.RankedAvgRankResult.RankStats;
import com.osudev.osutools.rankedavgrank.model.RankedAvgRankResult.RatingStats;

import java.util.List;

/**
 * Pure statistical aggregations over collected opponent ranks/ratings.
 * Kept side-effect free and dependency-free so the math is unit-testable.
 */
final class Statistics {

    private Statistics() {
    }

    /** Global-rank stats, or {@code null} if no ranks were collected. */
    static RankStats rankStats(List<Long> ranks) {
        if (ranks.isEmpty()) {
            return null;
        }
        List<Long> sorted = ranks.stream().sorted().toList();
        int n = sorted.size();
        double sum = sorted.stream().mapToLong(Long::longValue).sum();
        double average = sum / n;
        double median = median(sorted.stream().mapToDouble(Long::doubleValue).toArray());
        return new RankStats(average, median, sorted.get(0), sorted.get(n - 1));
    }

    /** Ranked-play rating stats, or {@code null} if no ratings were collected. */
    static RatingStats ratingStats(List<Double> ratings, Long poolId) {
        if (ratings.isEmpty()) {
            return null;
        }
        List<Double> sorted = ratings.stream().sorted().toList();
        int n = sorted.size();
        double average = sorted.stream().mapToDouble(Double::doubleValue).sum() / n;
        double median = median(sorted.stream().mapToDouble(Double::doubleValue).toArray());
        return new RatingStats(poolId, n, average, median, sorted.get(n - 1), sorted.get(0));
    }

    /** Median of an already-sorted array (averaging the two middle values for even counts). */
    private static double median(double[] sorted) {
        int n = sorted.length;
        return (n % 2 == 0) ? (sorted[n / 2 - 1] + sorted[n / 2]) / 2.0 : sorted[n / 2];
    }
}

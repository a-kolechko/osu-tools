package com.osudev.osutools.rankedavgrank.service;

import com.osudev.osutools.rankedavgrank.model.RankedAvgRankResult.RankStats;
import com.osudev.osutools.rankedavgrank.model.RankedAvgRankResult.RatingStats;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class StatisticsTest {

    @Test
    void rankStatsForOddCount() {
        RankStats s = Statistics.rankStats(List.of(30L, 10L, 20L));
        assertThat(s.average()).isEqualTo(20.0);
        assertThat(s.median()).isEqualTo(20.0);
        assertThat(s.best()).isEqualTo(10L);   // lowest rank number = best
        assertThat(s.worst()).isEqualTo(30L);
    }

    @Test
    void rankStatsForEvenCountAveragesMiddleTwo() {
        RankStats s = Statistics.rankStats(List.of(40L, 10L, 30L, 20L));
        assertThat(s.average()).isEqualTo(25.0);
        assertThat(s.median()).isEqualTo(25.0); // (20 + 30) / 2
        assertThat(s.best()).isEqualTo(10L);
        assertThat(s.worst()).isEqualTo(40L);
    }

    @Test
    void rankStatsEmptyIsNull() {
        assertThat(Statistics.rankStats(List.of())).isNull();
    }

    @Test
    void ratingStatsCarriesPoolAndExtremes() {
        RatingStats s = Statistics.ratingStats(List.of(1500.0, 1000.0, 2000.0), 42L);
        assertThat(s.poolId()).isEqualTo(42L);
        assertThat(s.count()).isEqualTo(3);
        assertThat(s.average()).isEqualTo(1500.0);
        assertThat(s.median()).isEqualTo(1500.0);
        assertThat(s.max()).isEqualTo(2000.0);
        assertThat(s.min()).isEqualTo(1000.0);
    }

    @Test
    void ratingStatsEmptyIsNull() {
        assertThat(Statistics.ratingStats(List.of(), 1L)).isNull();
    }
}

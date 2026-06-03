package com.osudev.osutools.rankedavgrank.service;

import com.osudev.osutools.rankedavgrank.client.OsuApiDtos.LeaderboardEntry;
import com.osudev.osutools.rankedavgrank.client.OsuApiDtos.LeaderboardResponse;
import com.osudev.osutools.rankedavgrank.client.OsuApiDtos.MatchmakingStats;
import com.osudev.osutools.rankedavgrank.client.OsuApiDtos.Room;
import com.osudev.osutools.rankedavgrank.client.OsuApiDtos.RoomsResponse;
import com.osudev.osutools.rankedavgrank.client.OsuApiDtos.UserResponse;
import com.osudev.osutools.rankedavgrank.client.OsuClient;
import com.osudev.osutools.rankedavgrank.model.Period;
import com.osudev.osutools.rankedavgrank.model.RankedAvgRankResult;
import com.osudev.osutools.rankedavgrank.model.RankedAvgRankResult.OpponentRank;
import com.osudev.osutools.rankedavgrank.model.RankedAvgRankResult.OpponentRating;
import com.osudev.osutools.rankedavgrank.model.RankedAvgRankResult.RankStats;
import com.osudev.osutools.rankedavgrank.model.RankedAvgRankResult.RatingStats;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Computes the average rank (and ranked-play rating) of a user's opponents in
 * osu! ranked play.
 */
@Service
public class RankedAvgRankService {

    private static final Logger log = LoggerFactory.getLogger(RankedAvgRankService.class);

    private final OsuClient client;

    public RankedAvgRankService(OsuClient client) {
        this.client = client;
    }

    public RankedAvgRankResult analyze(long userId, Period period) {
        Instant cutoff = period.cutoff();

        List<Room> rooms = getAllUserRankedRooms(userId, cutoff);
        if (rooms.isEmpty()) {
            return empty(userId, period);
        }

        // Collect unique opponent IDs across all room leaderboards (excluding the user).
        Set<Long> opponentIds = new LinkedHashSet<>();
        for (Room room : rooms) {
            try {
                LeaderboardResponse lb = client.getRoomLeaderboard(room.id());
                if (lb == null || lb.leaderboard() == null) {
                    continue;
                }
                for (LeaderboardEntry entry : lb.leaderboard()) {
                    if (entry.user() != null && entry.user().id() != userId) {
                        opponentIds.add(entry.user().id());
                    }
                }
            } catch (RuntimeException e) {
                log.warn("Failed to get leaderboard for room {}: {}", room.id(), e.getMessage());
            }
        }

        if (opponentIds.isEmpty()) {
            return new RankedAvgRankResult(userId, period.label(), rooms.size(), 0, 0, 0,
                    null, null, List.of(), List.of());
        }

        // The user's own ranked-play pool (max pool id) so opponent ratings come from the same pool.
        Long selfPoolId = matchmakingStats(safeGetUser(userId))
                .stream()
                .map(MatchmakingStats::poolId)
                .max(Long::compareTo)
                .orElse(null);

        List<Long> ranks = new ArrayList<>();
        List<Double> ratings = new ArrayList<>();
        Map<Long, OpponentInfo> opponentData = new LinkedHashMap<>();

        for (long oppId : opponentIds) {
            UserResponse user = safeGetUser(oppId);
            if (user == null) {
                continue;
            }

            Long rank = user.statistics() != null ? user.statistics().globalRank() : null;
            if (rank != null) {
                ranks.add(rank);
            }

            MatchmakingStats mm = pickPoolStats(matchmakingStats(user), selfPoolId);
            Double rating = mm != null ? mm.rating() : null;
            boolean provisional = mm != null && mm.isRatingProvisional();
            if (rating != null) {
                ratings.add(rating);
            }

            opponentData.put(oppId, new OpponentInfo(user.username(), rank, rating, provisional));
        }

        int rankedCount = ranks.size();
        int unrankedCount = opponentIds.size() - rankedCount;

        RankStats rankStats = Statistics.rankStats(ranks);
        RatingStats ratingStats = Statistics.ratingStats(ratings, selfPoolId);

        List<OpponentRating> topByRating = opponentData.values().stream()
                .filter(o -> o.rating() != null)
                .sorted(Comparator.comparingDouble(OpponentInfo::rating).reversed())
                .limit(10)
                .map(o -> new OpponentRating(o.name(), o.rating(), o.provisional()))
                .toList();

        List<OpponentRank> topByRank = opponentData.values().stream()
                .filter(o -> o.rank() != null)
                .sorted(Comparator.comparingLong(OpponentInfo::rank))
                .limit(10)
                .map(o -> new OpponentRank(o.name(), o.rank()))
                .toList();

        return new RankedAvgRankResult(userId, period.label(), rooms.size(), opponentIds.size(),
                rankedCount, unrankedCount, rankStats, ratingStats, topByRating, topByRank);
    }

    private List<Room> getAllUserRankedRooms(long userId, Instant cutoff) {
        List<Room> allRooms = new ArrayList<>();
        String cursor = null;

        while (true) {
            RoomsResponse resp = client.getUserRankedRooms(userId, cursor);
            if (resp == null || resp.rooms() == null || resp.rooms().isEmpty()) {
                break;
            }

            boolean stop = false;
            for (Room room : resp.rooms()) {
                if (cutoff != null && room.endsAt() != null) {
                    Instant endsAt = parseInstant(room.endsAt());
                    if (endsAt != null && endsAt.isBefore(cutoff)) {
                        stop = true;
                        break;
                    }
                }
                allRooms.add(room);
            }

            if (stop || resp.cursorString() == null) {
                break;
            }
            cursor = resp.cursorString();
        }

        return allRooms;
    }

    /** Match the same pool as the user, else fall back to the latest (max pool id). */
    private MatchmakingStats pickPoolStats(List<MatchmakingStats> stats, Long selfPoolId) {
        if (stats.isEmpty()) {
            return null;
        }
        if (selfPoolId != null) {
            return stats.stream().filter(s -> s.poolId() == selfPoolId).findFirst().orElse(null);
        }
        return stats.stream().max(Comparator.comparingLong(MatchmakingStats::poolId)).orElse(null);
    }

    private List<MatchmakingStats> matchmakingStats(UserResponse user) {
        return user != null && user.matchmakingStats() != null ? user.matchmakingStats() : List.of();
    }

    private UserResponse safeGetUser(long userId) {
        try {
            return client.getUser(userId);
        } catch (RuntimeException e) {
            log.warn("Failed to fetch user {}: {}", userId, e.getMessage());
            return null;
        }
    }

    private static Instant parseInstant(String value) {
        try {
            return OffsetDateTime.parse(value).toInstant();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static RankedAvgRankResult empty(long userId, Period period) {
        return new RankedAvgRankResult(userId, period.label(), 0, 0, 0, 0,
                null, null, List.of(), List.of());
    }

    private record OpponentInfo(String name, Long rank, Double rating, boolean provisional) {
    }
}

package com.osudev.osutools.popularmaps.service;

import com.osudev.osutools.common.OsuApiSupport;
import com.osudev.osutools.jobs.ProgressReporter;
import com.osudev.osutools.popularmaps.api.RankingsDtos.RankingsResponse;
import com.osudev.osutools.popularmaps.api.RankingsDtos.UserStatistics;
import com.osudev.osutools.popularmaps.model.Player;
import com.osudev.osutools.workspace.Artifact;
import com.osudev.osutools.workspace.ArtifactType;
import com.osudev.osutools.workspace.WorkspaceService;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Fetches players within a global-rank range across countries and stores them as
 * a PLAYERS artifact: per-country binary search
 * for the relevant ranking pages, fanned out with bounded concurrency.
 */
@Service
public class FetchPlayersService {

    private static final String OSU_RANKINGS_URL = "https://osu.ppy.sh/api/v2/rankings/osu/performance";
    private static final int MAX_PAGES_PER_COUNTRY = 200;
    private static final int PAGE_MARGIN = 2;

    private static final List<String> COUNTRY_CODES = List.of(
            "AD","AE","AF","AG","AI","AL","AM","AO","AR","AS","AT","AU","AW","AZ",
            "BA","BB","BD","BE","BF","BG","BH","BI","BJ","BM","BN","BO","BR","BS","BT","BW","BY","BZ",
            "CA","CD","CF","CG","CH","CI","CL","CM","CN","CO","CR","CU","CV","CW","CY","CZ",
            "DE","DJ","DK","DM","DO","DZ",
            "EC","EE","EG","ER","ES","ET",
            "FI","FJ","FK","FM","FO","FR",
            "GA","GB","GD","GE","GF","GH","GI","GL","GM","GN","GP","GQ","GR","GT","GU","GW","GY",
            "HK","HN","HR","HT","HU",
            "ID","IE","IL","IM","IN","IQ","IR","IS","IT",
            "JE","JM","JO","JP",
            "KE","KG","KH","KI","KM","KN","KP","KR","KW","KZ",
            "LA","LB","LC","LI","LK","LR","LS","LT","LU","LV","LY",
            "MA","MC","MD","ME","MG","MK","ML","MM","MN","MO","MQ","MR","MT","MU","MV","MW","MX","MY","MZ",
            "NA","NC","NE","NG","NI","NL","NO","NP","NR","NZ",
            "OM",
            "PA","PE","PF","PG","PH","PK","PL","PR","PS","PT","PW","PY",
            "QA",
            "RE","RO","RS","RU","RW",
            "SA","SB","SC","SD","SE","SG","SI","SK","SL","SM","SN","SO","SR","SS","ST","SV","SX","SY","SZ",
            "TC","TD","TG","TH","TJ","TL","TM","TN","TO","TR","TT","TV","TW","TZ",
            "UA","UG","US","UY","UZ",
            "VA","VC","VE","VG","VI","VN","VU",
            "WS",
            "XK",
            "YE",
            "ZA","ZM","ZW");

    private final OsuApiSupport api;
    private final WorkspaceService workspace;

    public FetchPlayersService(OsuApiSupport api, WorkspaceService workspace) {
        this.api = api;
        this.workspace = workspace;
    }

    public static List<String> defaultCountries() {
        return COUNTRY_CODES;
    }

    public String run(int minRank, int maxRank, List<String> countriesArg, ProgressReporter progress) {
        if (minRank <= 0 || maxRank <= 0 || minRank > maxRank) {
            throw new IllegalArgumentException("Invalid rank range: min=" + minRank + " max=" + maxRank);
        }
        List<String> countries = (countriesArg == null || countriesArg.isEmpty())
                ? COUNTRY_CODES
                : countriesArg.stream().map(s -> s.trim().toUpperCase()).filter(s -> !s.isEmpty()).toList();
        if (countries.isEmpty()) {
            throw new IllegalArgumentException("No countries specified.");
        }

        progress.setTotal(countries.size());
        progress.log("Fetching players with global rank " + minRank + " - " + maxRank
                + " across " + countries.size() + " countries...");

        Map<String, Future<List<Player>>> futures = new LinkedHashMap<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(OsuApiSupport.MAX_CONCURRENT)) {
            for (String country : countries) {
                futures.put(country, pool.submit(() -> collectPlayersForCountry(country, minRank, maxRank)));
            }

            List<Player> all = new ArrayList<>();
            Map<Long, Boolean> seen = new LinkedHashMap<>();
            for (Map.Entry<String, Future<List<Player>>> e : futures.entrySet()) {
                String country = e.getKey();
                try {
                    int added = 0;
                    for (Player p : e.getValue().get()) {
                        if (seen.putIfAbsent(p.id(), Boolean.TRUE) == null) {
                            all.add(p);
                            added++;
                        }
                    }
                    progress.increment();
                    progress.log(country + ": +" + added + " players (total: " + all.size() + ")");
                } catch (ExecutionException ex) {
                    progress.increment();
                    progress.log(country + ": ERROR: " + rootMessage(ex));
                }
            }

            all.sort((a, b) -> Long.compare(a.globalRank(), b.globalRank()));

            Artifact artifact = workspace.writeJson(ArtifactType.PLAYERS, "players.json",
                    "rank " + minRank + "-" + maxRank + ", " + countries.size() + " countries → "
                            + all.size() + " players",
                    "fetch-players", all);
            progress.log("Done! " + all.size() + " unique players. Artifact " + artifact.id());
            return artifact.id();
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("fetch-players interrupted", ie);
        }
    }

    private List<Player> collectPlayersForCountry(String country, int minRank, int maxRank) {
        OptionalLong firstBest = bestRankOnPage(country, 1);
        if (firstBest.isEmpty() || firstBest.getAsLong() > maxRank) {
            return List.of();
        }

        int startPage = Math.max(1, binarySearchPage(country, minRank) - PAGE_MARGIN);
        int endPage = Math.min(MAX_PAGES_PER_COUNTRY, binarySearchPage(country, maxRank) + PAGE_MARGIN);

        List<Player> players = new ArrayList<>();
        for (int page = startPage; page <= endPage; page++) {
            RankingsResponse resp = fetchCountryRankings(country, page);
            if (resp.ranking() == null || resp.ranking().isEmpty()) {
                break;
            }
            boolean allAboveMax = true;
            for (UserStatistics stat : resp.ranking()) {
                if (stat.globalRank() == null || stat.globalRank() <= 0) {
                    continue;
                }
                long rank = stat.globalRank();
                if (rank <= maxRank) {
                    allAboveMax = false;
                }
                if (rank >= minRank && rank <= maxRank && stat.user() != null) {
                    players.add(new Player(stat.user().id(), stat.user().username(),
                            stat.user().countryCode(), rank, stat.pp() != null ? stat.pp() : 0.0));
                }
            }
            if (allAboveMax) {
                break;
            }
        }
        return players;
    }

    /** First page whose best (lowest) global rank >= target, 1-indexed (binary search). */
    private int binarySearchPage(String country, int targetRank) {
        int lo = 1, hi = MAX_PAGES_PER_COUNTRY;
        while (lo < hi) {
            int mid = lo + (hi - lo) / 2;
            OptionalLong best = bestRankOnPage(country, mid);
            if (best.isPresent() && best.getAsLong() < targetRank) {
                lo = mid + 1;
            } else {
                hi = mid;
            }
        }
        return lo;
    }

    private OptionalLong bestRankOnPage(String country, int page) {
        RankingsResponse resp = fetchCountryRankings(country, page);
        if (resp.ranking() == null) {
            return OptionalLong.empty();
        }
        return resp.ranking().stream()
                .map(UserStatistics::globalRank)
                .filter(r -> r != null && r > 0)
                .mapToLong(Long::longValue)
                .min();
    }

    private RankingsResponse fetchCountryRankings(String country, int page) {
        UriComponentsBuilder b = UriComponentsBuilder.fromUriString(OSU_RANKINGS_URL)
                .queryParam("country", country)
                .queryParam("filter", "all");
        if (page > 1) {
            b.queryParam("cursor[page]", page);
        }
        URI uri = b.encode().build().toUri();
        return api.get(uri, RankingsResponse.class);
    }

    private static String rootMessage(Throwable t) {
        Throwable c = t;
        while (c.getCause() != null) {
            c = c.getCause();
        }
        return c.getMessage() != null ? c.getMessage() : c.toString();
    }
}

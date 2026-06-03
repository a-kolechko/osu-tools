package com.osudev.osutools.popularmaps.service;

import com.osudev.osutools.popularmaps.model.BeatmapPopularity;
import com.osudev.osutools.popularmaps.model.LocalScore;
import com.osudev.osutools.workspace.Artifact;
import com.osudev.osutools.workspace.ArtifactType;
import com.osudev.osutools.workspace.WorkspaceService;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Filters a popularity/analysis/pp-index artifact by mods and metric thresholds,
 * sorts, and writes a FILTERED artifact (plus an optional fixed-width PRETTY_TEXT
 * artifact). Runs synchronously.
 */
@Service
public class FilterService {

    private final WorkspaceService workspace;

    public FilterService(WorkspaceService workspace) {
        this.workspace = workspace;
    }

    public enum SortKey {
        PLAYERS, TECH, STARS, STREAM, STAMINA, BPM, PP_INDEX;

        public static SortKey parse(String s) {
            return switch (s == null ? "players" : s.toLowerCase(Locale.ROOT)) {
                case "players", "player_count", "popularity" -> PLAYERS;
                case "tech", "tech_score" -> TECH;
                case "stars", "star", "star_rating", "sr" -> STARS;
                case "stream", "stream_ratio" -> STREAM;
                case "stamina", "stamina_peak" -> STAMINA;
                case "bpm" -> BPM;
                case "ppindex", "pp_index", "pp" -> PP_INDEX;
                default -> throw new IllegalArgumentException("unknown sort key '" + s
                        + "' (valid: players, tech, stars, stream, stamina, bpm, ppindex)");
            };
        }
    }

    public record FilterParams(
            List<String> mods, Double bpmMin, Double bpmMax, Double minStreamRatio, Double minStamina,
            Double minTech, Double minPpIndex, Double starMin, Double starMax, String sort,
            Set<Long> excludedIds, boolean pretty) {
    }

    public record FilterResult(String filteredArtifactId, String prettyArtifactId, int before, int after) {
    }

    public FilterResult run(String inputArtifactId, FilterParams p) {
        SortKey sortKey = SortKey.parse(p.sort());
        List<BeatmapPopularity> all = workspace.readList(inputArtifactId, BeatmapPopularity.class);
        Set<Long> excluded = p.excludedIds() != null ? p.excludedIds() : Set.of();

        List<BeatmapPopularity> result = all.stream()
                .filter(e -> p.mods().contains(e.mods)
                        && !excluded.contains(e.beatmapId)
                        && (p.bpmMin() == null || e.bpm >= p.bpmMin())
                        && (p.bpmMax() == null || e.bpm <= p.bpmMax())
                        && atLeast(e.streamRatio, p.minStreamRatio())
                        && atLeast(e.staminaPeak, p.minStamina())
                        && atLeast(e.techScore, p.minTech())
                        && atLeast(e.ppIndex, p.minPpIndex())
                        && atLeast(e.starRating, p.starMin())
                        && atMost(e.starRating, p.starMax()))
                .sorted(comparator(sortKey))
                .toList();

        Artifact filtered = workspace.writeJson(ArtifactType.FILTERED, "filtered.json",
                "mods " + String.join(",", p.mods()) + ", sort " + p.sort() + " → " + result.size()
                        + " maps", "filter", result);

        String prettyId = null;
        if (p.pretty()) {
            Artifact pretty = workspace.writeText(ArtifactType.PRETTY_TEXT, "filtered.txt",
                    "pretty: " + result.size() + " maps", "filter", renderPretty(result));
            prettyId = pretty.id();
        }
        return new FilterResult(filtered.id(), prettyId, all.size(), result.size());
    }

    private static boolean atLeast(Double value, Double min) {
        if (min == null) {
            return true;
        }
        return value != null && value >= min;
    }

    private static boolean atMost(Double value, Double max) {
        if (max == null) {
            return true;
        }
        return value != null && value <= max;
    }

    private static Comparator<BeatmapPopularity> comparator(SortKey key) {
        return switch (key) {
            case PLAYERS -> Comparator.comparingInt((BeatmapPopularity e) -> e.playerCount).reversed();
            case TECH -> byDescDouble(e -> e.techScore);
            case STARS -> byDescDouble(e -> e.starRating);
            case STREAM -> byDescDouble(e -> e.streamRatio);
            case STAMINA -> byDescDouble(e -> e.staminaPeak);
            case BPM -> Comparator.comparingDouble((BeatmapPopularity e) -> e.bpm).reversed();
            case PP_INDEX -> byDescDouble(e -> e.ppIndex);
        };
    }

    private interface DoubleField {
        Double get(BeatmapPopularity e);
    }

    private static Comparator<BeatmapPopularity> byDescDouble(DoubleField f) {
        return Comparator.comparingDouble((BeatmapPopularity e) -> {
            Double v = f.get(e);
            return v != null ? v : 0.0;
        }).reversed();
    }

    // ── pretty one-liner formatter ──

    private static String renderPretty(List<BeatmapPopularity> entries) {
        int idWidth = entries.stream().mapToInt(e -> Long.toString(e.beatmapId).length()).max().orElse(0);
        int countWidth = entries.stream().mapToInt(e -> Integer.toString(e.playerCount).length()).max().orElse(0);
        int accWidth = 9;
        int scoreColWidth = 30;

        StringBuilder sb = new StringBuilder();
        for (BeatmapPopularity e : entries) {
            String sr = e.streamRatio == null ? "   -" : fmt("%.0f%%", e.streamRatio * 100.0);
            String stam = e.staminaPeak == null ? "     -" : fmt("%6.1f", e.staminaPeak);
            String stamTotal = e.staminaTotal == null ? "     -" : fmt("%6.1f", e.staminaTotal);
            String tech = e.techScore == null ? "   -" : fmt("%4.2f", e.techScore);
            String star = e.starRating == null ? "   -" : fmt("%4.2f", e.starRating);
            String ppi = e.ppIndex == null ? "    -" : fmt("%5.2f", e.ppIndex);
            String pp = e.refPp == null ? "     -" : fmt("%6.0f", e.refPp);
            String score = bestScoreString(e.localScores);

            sb.append(padRight(Long.toString(e.beatmapId), idWidth)).append(" | ")
                    .append(padRight(score, scoreColWidth)).append(" | ")
                    .append(padLeft(fmt("%.2f%%", e.avgAccuracy * 100.0), accWidth)).append(" | ")
                    .append(padLeft(Integer.toString(e.playerCount), countWidth)).append(" | ")
                    .append("STAR").append(star)
                    .append(" PPI").append(ppi)
                    .append(" PP").append(pp)
                    .append(" AR").append(padRight(fmt("%.1f", e.ar), 4))
                    .append(" BPM").append(padRight(fmt("%.0f", e.bpm), 6))
                    .append(" CS").append(padRight(fmt("%.1f", e.cs), 4))
                    .append(" SR").append(padLeft(sr, 4))
                    .append(" STM").append(stam)
                    .append(" STMT").append(stamTotal)
                    .append(" TECH").append(tech)
                    .append(" | ").append(e.title).append(" - ").append(e.version)
                    .append(" [").append(e.mods).append("]")
                    .append('\n');
        }
        return sb.toString();
    }

    private static String bestScoreString(List<LocalScore> scores) {
        if (scores == null || scores.isEmpty()) {
            return "";
        }
        LocalScore best = scores.stream()
                .min(Comparator.comparingInt((LocalScore s) -> s.numMisses)
                        .thenComparing(Comparator.comparingDouble((LocalScore s) -> s.accuracy).reversed()))
                .orElse(null);
        if (best == null) {
            return "";
        }
        return fmt("%.2f%% %dm %dx [%s]", best.accuracy * 100.0, best.numMisses, best.maxCombo, best.mods);
    }

    private static String fmt(String fmt, Object... args) {
        return String.format(Locale.US, fmt, args);
    }

    private static String padRight(String s, int width) {
        return s.length() >= width ? s : s + " ".repeat(width - s.length());
    }

    private static String padLeft(String s, int width) {
        return s.length() >= width ? s : " ".repeat(width - s.length()) + s;
    }
}

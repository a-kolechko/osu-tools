package com.osudev.osutools.popularmaps.api;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * osu! {@code /beatmaps/{b}/scores/users/{u}/all} response subset. Mods come back
 * either as bare acronym strings (legacy) or {@code {"acronym": "HD", ...}} objects
 * (new format); {@link ModListDeserializer} normalizes both to {@code List<String>}.
 */
public final class UserMapScoreDtos {

    private UserMapScoreDtos() {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AllScoresResponse(List<RawScore> scores) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RawScore(
            Long id,
            double accuracy,
            @JsonProperty("max_combo") Long maxCombo,
            @JsonDeserialize(using = ModListDeserializer.class) List<String> mods,
            Double pp,
            String rank,
            @JsonProperty("total_score") Long totalScore,
            Long score,
            @JsonProperty("created_at") String createdAt,
            Boolean passed) {
    }

    public static class ModListDeserializer extends JsonDeserializer<List<String>> {
        @Override
        public List<String> deserialize(JsonParser p, DeserializationContext ctx) throws IOException {
            List<String> result = new ArrayList<>();
            JsonNode node = p.getCodec().readTree(p);
            if (node != null && node.isArray()) {
                for (JsonNode el : node) {
                    if (el.isTextual()) {
                        result.add(el.asText());
                    } else if (el.isObject() && el.hasNonNull("acronym")) {
                        result.add(el.get("acronym").asText());
                    }
                }
            }
            return result;
        }
    }
}

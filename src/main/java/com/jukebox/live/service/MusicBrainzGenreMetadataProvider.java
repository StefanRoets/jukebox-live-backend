package com.jukebox.live.service;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Component
public class MusicBrainzGenreMetadataProvider implements GenreMetadataProvider {
    private static final long MIN_REQUEST_INTERVAL_NANOS = 1_100_000_000L;
    private static final int MAX_RECORDINGS = 5;

    private final RestClient musicBrainz;
    private long lastRequestNanos;

    public MusicBrainzGenreMetadataProvider(
            @Value("${jukebox.artwork.musicbrainz-user-agent:JukeBoxLive/1.0 (https://jukebox.live)}") String userAgent) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(3_000);
        requestFactory.setReadTimeout(5_000);

        this.musicBrainz = RestClient.builder()
                .baseUrl("https://musicbrainz.org/ws/2")
                .requestFactory(requestFactory)
                .defaultHeader(HttpHeaders.USER_AGENT, userAgent)
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    @Override
    public Optional<String> findGenre(String title, String artist) {
        if (title == null || title.isBlank() || artist == null || artist.isBlank()) {
            return Optional.empty();
        }

        if (artist.equalsIgnoreCase("Unknown Artist")) {
            return Optional.empty();
        }

        String query = "recording:" + quote(title) + " AND artist:" + quote(artist);
        JsonNode response = musicBrainzGet(() -> musicBrainz.get()
                .uri(uriBuilder -> uriBuilder.path("recording")
                        .queryParam("query", query)
                        .queryParam("fmt", "json")
                        .queryParam("limit", MAX_RECORDINGS)
                        .build())
                .retrieve()
                .body(JsonNode.class));

        JsonNode recordings = response == null ? null : response.path("recordings");
        if (recordings == null || !recordings.isArray()) {
            return Optional.empty();
        }

        List<JsonNode> matches = new ArrayList<>();
        recordings.forEach(matches::add);
        matches.sort(Comparator.comparingInt((JsonNode recording) -> recording.path("score").asInt(0)).reversed());

        for (JsonNode recording : matches) {
            String recordingTitle = recording.path("title").asText("");
            String recordingArtist = artistCredit(recording.path("artist-credit"));
            if (recording.path("score").asInt(0) < 90
                    || !sameText(recordingTitle, title)
                    || !sameText(recordingArtist, artist)) {
                continue;
            }

            JsonNode tags = recording.path("tags");
            if (!tags.isArray() || tags.isEmpty()) {
                String recordingId = recording.path("id").asText("");
                if (!recordingId.isBlank()) {
                    JsonNode details = musicBrainzGet(() -> musicBrainz.get()
                            .uri(uriBuilder -> uriBuilder.path("recording/{id}")
                                    .queryParam("inc", "tags")
                                    .queryParam("fmt", "json")
                                    .build(recordingId))
                            .retrieve()
                            .body(JsonNode.class));
                    tags = details == null ? null : details.path("tags");
                }
            }
            Optional<String> genre = highestVotedGenre(tags);
            if (genre.isPresent()) {
                return genre;
            }
        }
        return Optional.empty();
    }

    static Optional<String> highestVotedGenre(JsonNode tags) {
        if (tags == null || !tags.isArray()) {
            return Optional.empty();
        }

        List<JsonNode> orderedTags = new ArrayList<>();
        tags.forEach(orderedTags::add);
        orderedTags.sort(Comparator.comparingInt((JsonNode tag) -> tag.path("count").asInt(0)).reversed());

        for (JsonNode tag : orderedTags) {
            String name = tag.path("name").asText("").strip();
            if (name.isEmpty() || isNonGenreTag(name)) {
                continue;
            }
            String normalized = name.toLowerCase(Locale.ROOT);
            if (normalized.equals("pop") || normalized.equals("rock")) {
                return Optional.of(normalized.equals("pop") ? "Pop" : "Rock");
            }
            return Optional.of(titleCase(name));
        }
        return Optional.empty();
    }

    private JsonNode musicBrainzGet(java.util.function.Supplier<JsonNode> request) {
        synchronized (this) {
            long waitNanos = MIN_REQUEST_INTERVAL_NANOS - (System.nanoTime() - lastRequestNanos);
            if (lastRequestNanos != 0 && waitNanos > 0) {
                try {
                    Thread.sleep(waitNanos / 1_000_000L, (int) (waitNanos % 1_000_000L));
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("Music genre lookup was interrupted.", exception);
                }
            }
            lastRequestNanos = System.nanoTime();
            return request.get();
        }
    }

    private static String artistCredit(JsonNode artistCredit) {
        if (artistCredit == null || !artistCredit.isArray()) {
            return "";
        }
        StringBuilder result = new StringBuilder();
        for (JsonNode credit : artistCredit) {
            String name = credit.path("name").asText("");
            if (name.isBlank()) {
                name = credit.path("artist").path("name").asText("");
            }
            result.append(name).append(credit.path("joinphrase").asText(""));
        }
        return result.toString().strip();
    }

    private static boolean sameText(String left, String right) {
        return normalize(left).equals(normalize(right));
    }

    private static String normalize(String value) {
        return value == null ? "" : value.strip().toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    private static String quote(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static boolean isNonGenreTag(String name) {
        String normalized = name.strip().toLowerCase(Locale.ROOT);
        return normalized.equals("unknown")
                || normalized.equals("seen live")
                || normalized.equals("favorites")
                || normalized.equals("favorite")
                || normalized.equals("my favorites")
                || normalized.equals("albums i own");
    }

    private static String titleCase(String value) {
        StringBuilder result = new StringBuilder(value.length());
        boolean capitalize = true;
        for (char character : value.toLowerCase(Locale.ROOT).toCharArray()) {
            if (Character.isLetterOrDigit(character) && capitalize) {
                result.append(Character.toTitleCase(character));
                capitalize = false;
            } else {
                result.append(character);
                capitalize = !Character.isLetterOrDigit(character);
            }
        }
        return result.toString();
    }
}

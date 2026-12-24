package com.jukebox.live.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MusicBrainzGenreMetadataProviderTest {
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void keepsBroadPopAndRockGenres() throws Exception {
        assertThat(MusicBrainzGenreMetadataProvider.highestVotedGenre(objectMapper.readTree("""
                [
                  {"name":"pop","count":14},
                  {"name":"indie pop","count":9}
                ]
                """))).contains("Pop");
        assertThat(MusicBrainzGenreMetadataProvider.highestVotedGenre(objectMapper.readTree("""
                [
                  {"name":"rock","count":12},
                  {"name":"alternative rock","count":8}
                ]
                """))).contains("Rock");
    }

    @Test
    void choosesHighestVotedDetailedGenreAndFormatsIt() throws Exception {
        assertThat(MusicBrainzGenreMetadataProvider.highestVotedGenre(objectMapper.readTree("""
                [
                  {"name":"indie rock","count":11},
                  {"name":"alternative","count":7}
                ]
                """))).contains("Indie Rock");
    }

    @Test
    void ignoresNonGenreTags() throws Exception {
        assertThat(MusicBrainzGenreMetadataProvider.highestVotedGenre(objectMapper.readTree("""
                [
                  {"name":"seen live","count":20},
                  {"name":"synthwave","count":4}
                ]
                """))).contains("Synthwave");
    }
}

package com.jukebox.live.security;

import com.jukebox.live.service.ArtworkCacheService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ArtworkCacheSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ArtworkCacheService artworkCacheService;

    @Test
    void servesCachedArtworkWithoutAnAuthorizationHeader() throws Exception {
        String cacheKey = "embedded-" + "a".repeat(64);
        byte[] image = new byte[] { (byte) 0xff, (byte) 0xd8, (byte) 0xff };
        when(artworkCacheService.resource(cacheKey)).thenReturn(new ByteArrayResource(image));
        when(artworkCacheService.contentType(cacheKey)).thenReturn(MediaType.IMAGE_JPEG_VALUE);

        mockMvc.perform(get("/api/library/artwork/cache/{cacheKey}", cacheKey))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_JPEG))
                .andExpect(content().bytes(image));
    }
}

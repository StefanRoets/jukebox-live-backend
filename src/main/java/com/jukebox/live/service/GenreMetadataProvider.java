package com.jukebox.live.service;

import java.util.Optional;

public interface GenreMetadataProvider {
    Optional<String> findGenre(String title, String artist);
}

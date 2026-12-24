package com.jukebox.live.service;

import com.jukebox.live.entity.Track;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;

@Service
public class ArtworkCacheService {
    // PRODUCTION NOTE [P15]: This cache is on the backend's local filesystem. Render's local
    // filesystem is ephemeral; use durable object storage or a safe regeneration strategy
    // for hosted artwork, while retaining local cache storage for development.
    private final Path cacheRoot;
    private final RestClient client = RestClient.builder().build();

    public ArtworkCacheService(@Value("${jukebox.artwork.cache-path:${user.home}/.jukebox-live/artwork-cache}") String cachePath) {
        this.cacheRoot = Path.of(cachePath).toAbsolutePath().normalize();
    }

    public String identityFor(Track track) {
        if (track.getMusicBrainzReleaseId() != null && !track.getMusicBrainzReleaseId().isBlank()) {
            return "release-" + sha256(track.getMusicBrainzReleaseId().strip().toLowerCase(Locale.ROOT));
        }
        String albumIdentity = normalize(track.getArtist()) + "\u001f" + normalize(track.getAlbum());
        if (track.getAlbum() == null || track.getAlbum().isBlank()) {
            albumIdentity += "\u001f" + normalize(track.getTitle());
        }
        return "metadata-" + sha256(albumIdentity);
    }

    public CachedArtwork cache(String identity, String remoteUrl) {
        if (remoteUrl == null || remoteUrl.isBlank()) return null;
        try {
            Files.createDirectories(cacheRoot);
            Path target = cacheRoot.resolve(identity + ".jpg").normalize();
            if (target.startsWith(cacheRoot) && Files.isRegularFile(target) && Files.size(target) > 0) {
                return cachedArtwork(identity, target, MediaType.IMAGE_JPEG_VALUE);
            }
            Path temporary = Files.createTempFile(cacheRoot, identity + "-", ".tmp");
            try (InputStream input = client.get().uri(remoteUrl).retrieve().body(InputStream.class)) {
                if (input == null) throw new IOException("Artwork response was empty");
                Files.copy(input, temporary, StandardCopyOption.REPLACE_EXISTING);
                if (Files.size(temporary) == 0) throw new IOException("Artwork response was empty");
                moveIntoPlace(temporary, target);
            } finally {
                Files.deleteIfExists(temporary);
            }
            return cachedArtwork(identity, target, MediaType.IMAGE_JPEG_VALUE);
        } catch (Exception ignored) {
            return existing(identity);
        }
    }

    public CachedArtwork cacheEmbedded(byte[] image, String mimeType) {
        String extension = extensionFor(mimeType);
        if (image == null || image.length == 0 || extension == null) return null;
        String normalizedMimeType = mimeTypeFor(extension);
        String identity = "embedded-" + HexFormat.of().formatHex(digest(image));
        try {
            Files.createDirectories(cacheRoot);
            Path target = cacheRoot.resolve(identity + "." + extension).normalize();
            if (!target.startsWith(cacheRoot)) return null;
            if (!Files.isRegularFile(target) || Files.size(target) == 0) {
                Path temporary = Files.createTempFile(cacheRoot, identity + "-", ".tmp");
                try {
                    Files.write(temporary, image);
                    moveIntoPlace(temporary, target);
                } finally {
                    Files.deleteIfExists(temporary);
                }
            }
            return cachedArtwork(identity, target, normalizedMimeType);
        } catch (IOException ignored) {
            return existing(identity);
        }
    }

    public CachedArtwork existing(String identity) {
        if (identity == null || !identity.matches("[a-z0-9-]{20,128}")) return null;
        for (String extension : new String[] { "jpg", "png", "gif", "webp" }) {
            try {
                Path target = cacheRoot.resolve(identity + "." + extension).normalize();
                if (target.startsWith(cacheRoot) && Files.isRegularFile(target) && Files.size(target) > 0) {
                    return cachedArtwork(identity, target, mimeTypeFor(extension));
                }
            } catch (IOException ignored) {
            }
        }
        return null;
    }

    public Resource resource(String identity) {
        CachedArtwork artwork = existing(identity);
        if (artwork == null) return null;
        try { return new UrlResource(artwork.path().toUri()); }
        catch (IOException ignored) { return null; }
    }

    public String contentType(String identity) {
        CachedArtwork artwork = existing(identity);
        return artwork == null ? MediaType.IMAGE_JPEG_VALUE : artwork.contentType();
    }

    private CachedArtwork cachedArtwork(String identity, Path path, String contentType) {
        return new CachedArtwork(identity, path, "/api/library/artwork/cache/" + identity, contentType);
    }

    private static void moveIntoPlace(Path temporary, Path target) throws IOException {
        try {
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static String extensionFor(String mimeType) {
        if (mimeType == null) return null;
        return switch (mimeType.toLowerCase(Locale.ROOT).split(";")[0].strip()) {
            case "image/jpeg", "image/jpg" -> "jpg";
            case "image/png" -> "png";
            case "image/gif" -> "gif";
            case "image/webp" -> "webp";
            default -> null;
        };
    }

    private static String mimeTypeFor(String extension) {
        return switch (extension) {
            case "png" -> MediaType.IMAGE_PNG_VALUE;
            case "gif" -> "image/gif";
            case "webp" -> "image/webp";
            default -> MediaType.IMAGE_JPEG_VALUE;
        };
    }

    private static byte[] digest(byte[] bytes) {
        try { return MessageDigest.getInstance("SHA-256").digest(bytes); }
        catch (Exception exception) { throw new IllegalStateException(exception); }
    }

    private static String normalize(String value) {
        return value == null ? "" : value.strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private static String sha256(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8))); }
        catch (Exception exception) { throw new IllegalStateException(exception); }
    }

    public record CachedArtwork(String identity, Path path, String localUrl, String contentType) {}
}

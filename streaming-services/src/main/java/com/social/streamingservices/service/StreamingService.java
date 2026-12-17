package com.social.streamingservices.service;

import com.social.streamingservices.dto.StreamingResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.time.Duration;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class StreamingService {
    private final S3Client s3Client;
    private final S3Presigner s3Presigner;

    @Value("${aws.s3.bucket-name}")
    private String bucketName;

    @Value("${aws.s3.presign-url-expiry}")
    private long expiry;

    private static final String ENCODED_PREFIX_FORMAT = "encoded/%s/";
    private static final String PLAYLIST_PATH_FORMAT = "/api/v1/stream/%s/playlist";
    private static final String PLAYLIST_SUFFIX = ".m3u8";

    /**
     * Returns the URL a player should open for a movie.
     * <p>
     * This deliberately points at this service's own playlist endpoint rather than a
     * presigned URL for master.m3u8 in S3. A player resolves the variant lines inside
     * a playlist relative to the URL it fetched the playlist from, so handing out a
     * direct S3 URL makes it request "1080p/playlist.m3u8" from S3 with no signature
     * attached, which S3 rejects with 403. Routing through this endpoint lets every
     * nested reference be rewritten on the way out.
     */
    public StreamingResponse getStreamingUrl(UUID movieId, String playlistKey, String baseUrl) {
        log.info("Getting streaming URL for movie: {}", movieId);
        validatePlaylistKey(movieId, playlistKey);
        return StreamingResponse.builder()
                .movieId(movieId)
                .streamingUrl(playlistEndpoint(movieId, playlistKey, baseUrl))
                .quality("1080p, 720p, 480p, 360p")
                .expireInMinutes(expiry)
                .build();
    }

    /**
     * Reads a playlist from S3 and rewrites every media reference in it so the player
     * can fetch it. Nested playlists are pointed back at this endpoint (so their own
     * children get rewritten in turn) while segments are presigned directly, since
     * they are leaves and need no further rewriting.
     */
    public String getSignedPlaylist(UUID movieId, String playlistKey, String baseUrl) {
        validatePlaylistKey(movieId, playlistKey);
        String basePath = playlistKey.substring(0, playlistKey.lastIndexOf('/') + 1);
        String m3u8Content = readFromS3(playlistKey);
        return rewriteM3u8SignedUrl(movieId, m3u8Content, basePath, baseUrl);
    }

    /**
     * Both public entry points take a key from outside this service - one from Redis,
     * one straight off a query parameter - and turn it into a presigned URL. Without
     * this check a caller could name any object in the bucket, including the raw
     * uploads under raw/, and be handed a signed URL for it.
     */
    private void validatePlaylistKey(UUID movieId, String playlistKey) {
        String requiredPrefix = String.format(ENCODED_PREFIX_FORMAT, movieId);
        if (playlistKey == null || playlistKey.isBlank()
                || !playlistKey.startsWith(requiredPrefix)
                || !playlistKey.endsWith(PLAYLIST_SUFFIX)
                || playlistKey.contains("..")) {
            throw new IllegalArgumentException(
                    "Playlist key must be a " + PLAYLIST_SUFFIX + " object under " + requiredPrefix);
        }
    }

    private String playlistEndpoint(UUID movieId, String playlistKey, String baseUrl) {
        return UriComponentsBuilder.fromUriString(baseUrl)
                .path(String.format(PLAYLIST_PATH_FORMAT, movieId))
                .queryParam("path", playlistKey)
                .build()
                .encode()
                .toUriString();
    }

    private String generatePresignedURL(String key) {
        GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                .bucket(bucketName)
                .key(key)
                .build();
        GetObjectPresignRequest getObjectPresignRequest = GetObjectPresignRequest.builder()
                .signatureDuration(Duration.ofMinutes(expiry))
                .getObjectRequest(getObjectRequest)
                .build();
        return s3Presigner.presignGetObject(getObjectPresignRequest)
                .url()
                .toString();
    }

    private String readFromS3(String s3Key) {
        GetObjectRequest request = GetObjectRequest.builder()
                .bucket(bucketName)
                .key(s3Key)
                .build();
        try (ResponseInputStream<GetObjectResponse> res = s3Client.getObject(request)) {
            return new BufferedReader(new InputStreamReader(res))
                    .lines()
                    .collect(Collectors.joining("\n"));
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private String rewriteM3u8SignedUrl(UUID movieId, String m3u8Content, String basePath, String baseUrl) {
        StringBuilder rewritten = new StringBuilder();
        for (String line : m3u8Content.split("\n")) {
            String trimmedLine = line.trim();
            if (trimmedLine.startsWith("#") || trimmedLine.isEmpty()) {
                rewritten.append(line).append("\n");
                continue;
            }
            String fullKey = basePath + trimmedLine;
            if (trimmedLine.endsWith(PLAYLIST_SUFFIX)) {
                rewritten.append(playlistEndpoint(movieId, fullKey, baseUrl)).append("\n");
            } else {
                rewritten.append(generatePresignedURL(fullKey)).append("\n");
            }
        }
        return rewritten.toString();
    }

}

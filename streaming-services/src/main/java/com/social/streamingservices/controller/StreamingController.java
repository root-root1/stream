package com.social.streamingservices.controller;

import com.social.streamingservices.dto.StreamingResponse;
import com.social.streamingservices.service.StreamingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/stream")
@Slf4j
@RequiredArgsConstructor
public class StreamingController {
    private final StreamingService streamingService;
    private final RedisTemplate<String, String> redisTemplate;
    private static final String MASTER_PLAYLIST_KEY_MAPPING = "streaming:playlist:";

    @GetMapping("/{movieId}")
    public ResponseEntity<StreamingResponse> getStreamingUrl(@PathVariable UUID movieId) {
        String playListKey = redisTemplate.opsForValue().get(MASTER_PLAYLIST_KEY_MAPPING + movieId.toString());
        if (playListKey == null) {
            return ResponseEntity.notFound().build();
        }
        StreamingResponse response = streamingService.getStreamingUrl(movieId, playListKey, baseUrl());
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{movieId}/playlist")
    public ResponseEntity<String> getSignedPlaylist(@PathVariable UUID movieId, @RequestParam String path) {
        String signedPlaylist = streamingService.getSignedPlaylist(movieId, path, baseUrl());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, "application/x-mpegURL")
                .body(signedPlaylist);
    }

    /**
     * Base URL of this service as the caller reached it, so rewritten playlist links
     * point back here rather than at a hardcoded host.
     */
    private String baseUrl() {
        return ServletUriComponentsBuilder.fromCurrentContextPath().toUriString();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<String> handleRejectedKey(IllegalArgumentException e) {
        log.warn("Rejected streaming request: {}", e.getMessage());
        return ResponseEntity.badRequest().body(e.getMessage());
    }

    @ExceptionHandler(NoSuchKeyException.class)
    public ResponseEntity<String> handleMissingObject(NoSuchKeyException e) {
        log.warn("Playlist object not found in S3");
        return ResponseEntity.notFound().build();
    }

}

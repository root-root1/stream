package com.social.contentservice.service;

import com.social.contentservice.models.VideoStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;

@Service
@Slf4j
@RequiredArgsConstructor
public class VideoUploadedEncodedEventConsumer {
    private final ContentService contentService;

    @KafkaListener(
            topics = "video.uploaded"
    )
    public void consumeVideoUploadedEvent(@Payload Map<String, Object> payload) {
        UUID movieId = UUID.fromString(payload.get("movieId").toString());
        String videoKey = payload.get("videoKey").toString();
        log.info("Video uploaded for movie: {} key: {}", movieId, videoKey);
        contentService.updateVideoKey(movieId, videoKey);
    }

    @KafkaListener(
            topics = "video.encoded"
    )
    public void consumeVideoEncodedEvent(@Payload Map<String, Object> payload) {
        UUID movieId = UUID.fromString(payload.get("movieId").toString());
        String hlsUrl = payload.get("hlsUrl").toString();
        boolean success = payload.get("success").toString().equals("true");
        if (success) {
            contentService.updateHlsUrl(movieId, hlsUrl);
        } else {
            String errorMessage = payload.get("errorMessage").toString();
            log.error("Video uploaded for movie: {} error: {}", movieId, errorMessage);
            contentService.updateVideoStatus(movieId, VideoStatus.FAILED);
        }
    }

}

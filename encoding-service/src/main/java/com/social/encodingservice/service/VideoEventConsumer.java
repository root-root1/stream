package com.social.encodingservice.service;


import com.social.encodingservice.event.VideoUploadedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class VideoEventConsumer {
    private final EncodingService encodingService;

    @KafkaListener(
            topics = "video.uploaded",
            groupId = "encoding-service-group"
    )
    public void consumeVideoUploadedEvent(VideoUploadedEvent event) {
        log.info("Received video uploaded event for movie {} file {}", event.getMovieId(), event.getFilename());
        try {
            encodingService.encodeVideo(event);
        }catch (Exception e){
            log.error("failed to encode video event for movie {} error {}", event.getMovieId(), e.getMessage());
        }
    }
}

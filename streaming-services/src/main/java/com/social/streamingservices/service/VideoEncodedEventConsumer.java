package com.social.streamingservices.service;

import com.social.streamingservices.event.VideoEncodedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@RequiredArgsConstructor
public class VideoEncodedEventConsumer {
    private final RedisTemplate<String, String> redisTemplate;
    private static final String MASTER_PLAYLIST_KEY_PREFIX = "streaming:playlist:";

    @KafkaListener(
            topics = "video.encoded",
            groupId = "streaming-service-group"
    )
    public void consume(VideoEncodedEvent event) {
        log.info("Received video encoded event for movie: {} success: {}", event.getMovieId(), event.isSuccess());
        if(event.isSuccess()) {
            String key = MASTER_PLAYLIST_KEY_PREFIX + event.getMovieId();
            redisTemplate.opsForValue().set(key, event.getMasterPlaylistKey());
            log.info("Master playlist key stored in redis for movie: {}", event.getMovieId());
        }else {
            log.error("Encoding failed for movie: {} - {}", event.getMovieId(), event.getErrorMessage());
        }
    }
}

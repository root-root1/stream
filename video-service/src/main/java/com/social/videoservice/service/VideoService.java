package com.social.videoservice.service;

import com.social.videoservice.event.VideoUploadedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;

import java.io.IOException;
import java.nio.file.Paths;
import java.util.UUID;

@Service
@Slf4j
@RequiredArgsConstructor
public class VideoService {
    private final S3Client s3Client;
    private final KafkaTemplate<String, VideoUploadedEvent> kafkaTemplate;
    @Value("${aws.s3.bucket-name}")
    private String bucketName;

    private static final String topic = "video.uploaded";

    public String uploadVideo(UUID movieId, MultipartFile file) throws IOException {
        log.info("Start video upload for movie {} file {} bucket name {}", movieId, file.getOriginalFilename(), bucketName);
        String videoKey = String.format("raw/%s/%s_%s", movieId, UUID.randomUUID(), safeFilename(file.getOriginalFilename()));
        PutObjectRequest putObjectRequest = PutObjectRequest.builder()
                .bucket(bucketName)
                .key(videoKey)
                .contentType(file.getContentType())
                .contentLength(file.getSize())
                .build();
        s3Client.putObject(putObjectRequest, RequestBody.fromInputStream(file.getInputStream(), file.getSize()));
        log.info("Video uploaded successfully for movie {} file {}", movieId, videoKey);

        // publish event kafka
        VideoUploadedEvent event = VideoUploadedEvent.builder()
                .movieId(movieId)
                .videoKey(videoKey)
                .bucketName(bucketName)
                .filename(file.getOriginalFilename())
                .fileSizeBytes(file.getSize())
                .build();
        kafkaTemplate.send(topic, movieId.toString(), event);
        log.info("Video event successfully for topic {} file {}", topic, videoKey);
        return videoKey;
    }

    /**
     * The uploaded filename is client supplied and becomes part of the S3 key, so it
     * is reduced to a single safe path segment. Without this, a name containing "/"
     * or ".." invents extra folders under raw/{movieId}/, and spaces or non-ASCII
     * characters produce keys that are awkward to sign and address later.
     */
    private String safeFilename(String originalFilename) {
        if (originalFilename == null || originalFilename.isBlank()) {
            return "video";
        }
        String name = Paths.get(originalFilename).getFileName().toString();
        name = name.replaceAll("[^A-Za-z0-9._-]", "_");
        while (name.startsWith(".")) {
            name = name.substring(1);
        }
        return name.isBlank() ? "video" : name;
    }

}


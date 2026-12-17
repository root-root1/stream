package com.social.videoservice.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VideoUploadedEvent {
    private UUID movieId;
    private String videoKey;
    private String bucketName;
    private String filename;
    private long fileSizeBytes;
}

package com.social.streamingservices.dto;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Builder
@Getter
@Setter
public class StreamingResponse {
    private UUID movieId;
    private String streamingUrl;
    private String quality;
    private long expireInMinutes;
}

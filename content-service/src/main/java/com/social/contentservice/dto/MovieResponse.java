package com.social.contentservice.dto;

import com.social.contentservice.models.Genre;
import com.social.contentservice.models.VideoStatus;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MovieResponse {
    private UUID movieId;

    private String title;
    private String description;

    private Genre genre;
    private String director;
    private String cast;
    private int releaseYear;
    private double rating;
    private String thumbnailUrl;
    private int duration;
    private String videoKey;
    private String hldUrl;

    private VideoStatus videoStatus;
    private LocalDateTime createdAt;
}

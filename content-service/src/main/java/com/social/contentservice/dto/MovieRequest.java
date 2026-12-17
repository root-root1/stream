package com.social.contentservice.dto;

import com.social.contentservice.models.Genre;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

@Builder
@NoArgsConstructor
@Getter
@Setter
@AllArgsConstructor
public class MovieRequest {
    @NotBlank(message = "Title is Required")
    private String title;
    private String description;
    @NotNull(message = "Genre is Required")
    private Genre genre;
    private String director;
    private String cast;
    private int releaseYear;
    private double rating;
    private String thumbnailUrl;
    private int durationMinutes;
}

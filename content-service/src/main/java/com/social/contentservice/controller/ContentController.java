package com.social.contentservice.controller;


import com.social.contentservice.dto.MovieRequest;
import com.social.contentservice.dto.MovieResponse;
import com.social.contentservice.models.Genre;
import com.social.contentservice.service.ContentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/movies")
@Slf4j
@RequiredArgsConstructor
public class ContentController {
    private final ContentService contentService;

    @PostMapping
    public ResponseEntity<MovieResponse> addMovie(@Valid @RequestBody MovieRequest movieRequest) {
        MovieResponse res = contentService.addMovie(movieRequest);
        return ResponseEntity.status(HttpStatus.CREATED).body(res);
    }

    @GetMapping
    public ResponseEntity<List<MovieResponse>> getAllMovies() {
        return ResponseEntity.ok(contentService.getAllMovies());
    }

    @GetMapping("/genre/{genre}")
    public ResponseEntity<List<MovieResponse>> getAllMoviesByGenre(@PathVariable Genre genre) {
        return ResponseEntity.ok(contentService.getAllMoviesByGenre(genre));
    }

    @GetMapping("/{movieId}")
    public ResponseEntity<MovieResponse> getAllMoviesById(@PathVariable UUID movieId) {
        return ResponseEntity.ok(contentService.getMovieById(movieId));
    }

    @GetMapping("/search")
    public ResponseEntity<List<MovieResponse>> searchMovies(@PathVariable String title) {
        return ResponseEntity.ok(contentService.searchMovie(title));
    }
}

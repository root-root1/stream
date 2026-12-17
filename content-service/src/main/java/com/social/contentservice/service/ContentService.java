package com.social.contentservice.service;

import com.social.contentservice.dto.MovieRequest;
import com.social.contentservice.dto.MovieResponse;
import com.social.contentservice.models.Genre;
import com.social.contentservice.models.Movie;
import com.social.contentservice.models.VideoStatus;
import com.social.contentservice.repository.MovieRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
@Slf4j
@RequiredArgsConstructor
public class ContentService {
    private final MovieRepository movieRepository;

    public MovieResponse addMovie(MovieRequest movieRequest) {
        log.info("Adding movie request {}", movieRequest.getTitle());

        Movie movie = Movie.builder()
                .title(movieRequest.getTitle())
                .description(movieRequest.getDescription())
                .genre(movieRequest.getGenre())
                .director(movieRequest.getDirector())
                .cast(movieRequest.getCast())
                .releaseYear(movieRequest.getReleaseYear())
                .thumbnailUrl(movieRequest.getThumbnailUrl())
                .duration(movieRequest.getDurationMinutes())
                .rating(movieRequest.getRating())
                .videoStatus(VideoStatus.PENDING)
                .build();

        Movie savedMovie = movieRepository.save(movie);
        log.info("Saved movie {}", savedMovie.getMovieId());
        return mapToResponse(savedMovie);
    }

    public List<MovieResponse> getAllMovies() {
        log.info("Getting all movies");
        return movieRepository.findAll()
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    public List<MovieResponse> getAllMoviesByGenre(Genre genre) {
        log.info("Getting all movies by genre {}", genre);
        return movieRepository.getMovieByGenre(genre)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    public MovieResponse getMovieById(UUID movieId) {
        log.info("Getting movie by id {}", movieId);
        Movie movie = movieRepository.getMovieByMovieId(movieId).orElseThrow(() -> new RuntimeException("Movie Not Found"));
        return mapToResponse(movie);
    }

    public List<MovieResponse> searchMovie(String title) {
        log.info("Searching movie by title {}", title);
        return movieRepository.searchByTitleContainingIgnoreCase(title)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    public void updateVideoKey(UUID movieId, String videoKey) {
        log.info("Updating video key for movie {}", movieId);
        Movie movie = movieRepository.getMovieByMovieId(movieId).orElseThrow(() -> new RuntimeException("Movie Not Found"));
        movie.setVideoKey(videoKey);
        movie.setVideoStatus(VideoStatus.UPLOADED);
        movieRepository.save(movie);
    }

    public void updateVideoStatus(UUID movieId, VideoStatus videoStatus) {
        log.info("Updating video status for movie {}", movieId);
        Movie movie = movieRepository.getMovieByMovieId(movieId).orElseThrow(() -> new RuntimeException("Movie Not Found"));
        movie.setVideoStatus(videoStatus);
        movieRepository.save(movie);
    }

    public void updateHlsUrl(UUID movieId, String hlsUrl) {
        log.info("Updating HLS Url for movie {}", movieId);
        Movie movie = movieRepository.getMovieByMovieId(movieId).orElseThrow(() -> new RuntimeException("Movie Not Found"));
        movie.setHldUrl(hlsUrl);
        movie.setVideoStatus(VideoStatus.READY);
        movieRepository.save(movie);
        log.info("Movie {} is now ready for streaming", movieId);
    }

    private MovieResponse mapToResponse(Movie savedMovie) {
        return MovieResponse.builder()
                .movieId(savedMovie.getMovieId())
                .title(savedMovie.getTitle())
                .description(savedMovie.getDescription())
                .genre(savedMovie.getGenre())
                .director(savedMovie.getDirector())
                .cast(savedMovie.getCast())
                .releaseYear(savedMovie.getReleaseYear())
                .rating(savedMovie.getRating())
                .thumbnailUrl(savedMovie.getThumbnailUrl())
                .duration(savedMovie.getDuration())
                .videoKey(savedMovie.getVideoKey())
                .hldUrl(savedMovie.getHldUrl())
                .videoStatus(savedMovie.getVideoStatus())
                .createdAt(savedMovie.getCreatedAt())
                .build();
    }
}

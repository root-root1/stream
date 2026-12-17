package com.social.contentservice.repository;

import com.social.contentservice.models.Genre;
import com.social.contentservice.models.Movie;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MovieRepository extends JpaRepository<Movie, UUID> {
    List<Movie> getMovieByGenre(Genre genre);
    Optional<Movie> getMovieByMovieId(UUID movieId);
    List<Movie> searchByTitleContainingIgnoreCase(String title);
}

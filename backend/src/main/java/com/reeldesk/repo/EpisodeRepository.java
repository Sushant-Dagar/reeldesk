package com.reeldesk.repo;

import com.reeldesk.domain.Episode;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface EpisodeRepository extends JpaRepository<Episode, Long> {

    @EntityGraph(attributePaths = "title")
    Optional<Episode> findWithTitleById(Long id);

    boolean existsByTitleIdAndSeasonNumberAndEpisodeNumber(Long titleId, int seasonNumber, int episodeNumber);
}

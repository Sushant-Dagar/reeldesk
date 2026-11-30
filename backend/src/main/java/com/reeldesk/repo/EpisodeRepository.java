package com.reeldesk.repo;

import com.reeldesk.domain.Episode;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface EpisodeRepository extends JpaRepository<Episode, Long> {

    @EntityGraph(attributePaths = "title")
    Optional<Episode> findWithTitleById(Long id);

    /** One query for a whole continue-watching row, titles included. */
    @EntityGraph(attributePaths = "title")
    List<Episode> findWithTitleByIdIn(Collection<Long> ids);

    boolean existsByTitleIdAndSeasonNumberAndEpisodeNumber(Long titleId, int seasonNumber, int episodeNumber);
}

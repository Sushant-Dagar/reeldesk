package com.reeldesk.repo;

import com.reeldesk.domain.Title;
import com.reeldesk.domain.TitleStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface TitleRepository extends JpaRepository<Title, Long>, JpaSpecificationExecutor<Title> {

    /** Category is fetched in the same query so listing pages do not trigger one extra query per row (N+1). */
    @Override
    @EntityGraph(attributePaths = "category")
    Page<Title> findAll(Specification<Title> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"category", "episodes"})
    Optional<Title> findWithEpisodesBySlug(String slug);

    @EntityGraph(attributePaths = {"category", "episodes"})
    Optional<Title> findWithEpisodesById(Long id);

    boolean existsBySlug(String slug);

    long countByStatus(TitleStatus status);
}

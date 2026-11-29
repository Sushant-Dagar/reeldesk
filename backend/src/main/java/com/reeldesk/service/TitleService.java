package com.reeldesk.service;

import com.reeldesk.domain.*;
import com.reeldesk.repo.CategoryRepository;
import com.reeldesk.repo.EpisodeRepository;
import com.reeldesk.repo.TitleRepository;
import com.reeldesk.repo.TitleSpecifications;
import com.reeldesk.web.dto.CatalogDtos.*;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;

@Service
public class TitleService {

    private final TitleRepository titles;
    private final CategoryRepository categories;
    private final EpisodeRepository episodes;
    private final Clock clock;

    public TitleService(TitleRepository titles, CategoryRepository categories, EpisodeRepository episodes, Clock clock) {
        this.titles = titles;
        this.categories = categories;
        this.episodes = episodes;
        this.clock = clock;
    }

    // ---- public catalog: only PUBLISHED titles are ever visible ----

    @Transactional(readOnly = true)
    public PageResponse<TitleSummary> publicCatalog(String query, String categorySlug, Pageable pageable) {
        var spec = TitleSpecifications.filter(TitleStatus.PUBLISHED, query, categorySlug);
        return PageResponse.of(titles.findAll(spec, pageable), Mappers::summary);
    }

    @Transactional(readOnly = true)
    public TitleDetail publicDetail(String slug) {
        return titles.findWithEpisodesBySlug(slug)
                .filter(t -> t.getStatus() == TitleStatus.PUBLISHED)
                .map(Mappers::detail)
                .orElseThrow(() -> new NotFoundException("Title not found"));
    }

    // ---- admin / CMS ----

    @Transactional(readOnly = true)
    public PageResponse<TitleSummary> adminList(TitleStatus status, String query, Pageable pageable) {
        return PageResponse.of(titles.findAll(TitleSpecifications.filter(status, query, null), pageable),
                Mappers::summary);
    }

    @Transactional(readOnly = true)
    public TitleDetail adminDetail(Long id) {
        return Mappers.detail(load(id));
    }

    @Transactional
    public TitleDetail create(TitleRequest req) {
        String slug = Slugs.unique(req.name(), titles::existsBySlug);
        Title title = new Title(slug, req.name().trim(), req.type(), clock.instant());
        apply(title, req);
        return Mappers.detail(titles.save(title));
    }

    @Transactional
    public TitleDetail update(Long id, TitleRequest req) {
        Title title = load(id);
        if (req.version() == null || req.version() != title.getVersion()) {
            throw new ConflictException("This title was changed by someone else. Reload and try again.");
        }
        title.setName(req.name().trim());
        title.setType(req.type());
        apply(title, req);
        title.touch(clock.instant());
        return Mappers.detail(titles.saveAndFlush(title));
    }

    /** A title can go live only when viewers would get a complete page: a poster, a category and something to play. */
    @Transactional
    public TitleDetail publish(Long id) {
        Title title = load(id);
        List<String> problems = new ArrayList<>();
        if (title.getPosterUrl() == null || title.getPosterUrl().isBlank()) {
            problems.add("posterUrl is required");
        }
        if (title.getCategory() == null) {
            problems.add("category is required");
        }
        if (title.getEpisodes().isEmpty()) {
            problems.add("at least one episode is required");
        }
        if (title.getType() == TitleType.MOVIE && title.getEpisodes().size() > 1) {
            problems.add("a movie must have exactly one video");
        }
        if (!problems.isEmpty()) {
            throw new BusinessRuleException("Title cannot be published yet", problems);
        }
        title.publish(clock.instant());
        return Mappers.detail(titles.saveAndFlush(title));
    }

    @Transactional
    public TitleDetail unpublish(Long id) {
        Title title = load(id);
        title.unpublish(clock.instant());
        return Mappers.detail(titles.saveAndFlush(title));
    }

    @Transactional
    public void delete(Long id) {
        if (!titles.existsById(id)) {
            throw new NotFoundException("Title not found");
        }
        titles.deleteById(id);
    }

    @Transactional
    public TitleDetail addEpisode(Long titleId, EpisodeRequest req) {
        Title title = load(titleId);
        if (episodes.existsByTitleIdAndSeasonNumberAndEpisodeNumber(titleId, req.seasonNumber(), req.episodeNumber())) {
            throw new ConflictException("S%dE%d already exists for this title".formatted(req.seasonNumber(), req.episodeNumber()));
        }
        title.addEpisode(new Episode(req.seasonNumber(), req.episodeNumber(), req.name().trim(),
                req.durationSeconds(), req.streamPath()));
        title.touch(clock.instant());
        return Mappers.detail(titles.saveAndFlush(title));
    }

    @Transactional
    public void deleteEpisode(Long episodeId) {
        Episode episode = episodes.findWithTitleById(episodeId)
                .orElseThrow(() -> new NotFoundException("Episode not found"));
        Title title = episode.getTitle();
        if (title.getStatus() == TitleStatus.PUBLISHED && title.getEpisodes().size() == 1) {
            throw new BusinessRuleException("Cannot remove the last episode of a published title",
                    List.of("unpublish the title first"));
        }
        title.getEpisodes().remove(episode);
        title.touch(clock.instant());
    }

    private Title load(Long id) {
        return titles.findWithEpisodesById(id).orElseThrow(() -> new NotFoundException("Title not found"));
    }

    private void apply(Title title, TitleRequest req) {
        title.setDescription(req.description());
        title.setReleaseYear(req.releaseYear());
        title.setMaturityRating(req.maturityRating());
        title.setPosterUrl(req.posterUrl());
        if (req.categoryId() == null) {
            title.setCategory(null);
        } else {
            Category category = categories.findById(req.categoryId())
                    .orElseThrow(() -> new NotFoundException("Category not found"));
            title.setCategory(category);
        }
    }
}

package com.reeldesk.service;

import com.reeldesk.domain.*;
import com.reeldesk.repo.CategoryRepository;
import com.reeldesk.repo.EpisodeRepository;
import com.reeldesk.repo.TitleRepository;
import com.reeldesk.web.dto.CatalogDtos.EpisodeRequest;
import com.reeldesk.web.dto.CatalogDtos.TitleDetail;
import com.reeldesk.web.dto.CatalogDtos.TitleRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TitleServiceTest {

    @Mock TitleRepository titles;
    @Mock CategoryRepository categories;
    @Mock EpisodeRepository episodes;

    private final Instant now = Instant.parse("2026-03-01T12:00:00Z");
    private TitleService service;

    @BeforeEach
    void setUp() {
        service = new TitleService(titles, categories, episodes, Clock.fixed(now, ZoneOffset.UTC));
    }

    private Title draftMovie() {
        return new Title("kota", "Kota", TitleType.MOVIE, now);
    }

    @Test
    void createGeneratesUniqueSlugAndStartsAsDraft() {
        when(titles.existsBySlug(anyString())).thenAnswer(inv -> inv.getArgument(0).equals("panchayat"));
        when(titles.save(any(Title.class))).thenAnswer(inv -> inv.getArgument(0));

        TitleDetail created = service.create(new TitleRequest("Panchayat", null, TitleType.SERIES,
                2020, "U/A 13+", null, null, null));

        assertThat(created.slug()).isEqualTo("panchayat-2");
        assertThat(created.status()).isEqualTo(TitleStatus.DRAFT);
    }

    @Test
    void publishListsEveryMissingRequirement() {
        when(titles.findWithEpisodesById(1L)).thenReturn(Optional.of(draftMovie()));

        assertThatThrownBy(() -> service.publish(1L))
                .isInstanceOfSatisfying(BusinessRuleException.class, ex -> assertThat(ex.getViolations())
                        .containsExactly("posterUrl is required", "category is required",
                                "at least one episode is required"));
        verify(titles, never()).saveAndFlush(any());
    }

    @Test
    void publishSetsStatusAndTimestampWhenComplete() {
        Title t = draftMovie();
        t.setPosterUrl("https://img.example.com/kota.jpg");
        t.setCategory(new Category("Drama", "drama"));
        t.addEpisode(new Episode(1, 1, "Kota", 5400, "kota/master.m3u8"));
        when(titles.findWithEpisodesById(1L)).thenReturn(Optional.of(t));
        when(titles.saveAndFlush(t)).thenReturn(t);

        TitleDetail published = service.publish(1L);

        assertThat(published.status()).isEqualTo(TitleStatus.PUBLISHED);
        assertThat(published.publishedAt()).isEqualTo(now);
    }

    @Test
    void updateWithStaleVersionIsRejected() {
        when(titles.findWithEpisodesById(1L)).thenReturn(Optional.of(draftMovie())); // version 0

        assertThatThrownBy(() -> service.update(1L, new TitleRequest("Kota 2", null, TitleType.MOVIE,
                null, null, null, null, 5L))).isInstanceOf(ConflictException.class);
    }

    @Test
    void duplicateEpisodeNumberIsAConflict() {
        when(titles.findWithEpisodesById(1L)).thenReturn(Optional.of(draftMovie()));
        when(episodes.existsByTitleIdAndSeasonNumberAndEpisodeNumber(1L, 1, 1)).thenReturn(true);

        assertThatThrownBy(() -> service.addEpisode(1L, new EpisodeRequest(1, 1, "Pilot", 1800, "a/master.m3u8")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("S1E1");
    }

    @Test
    void publicDetailHidesDrafts() {
        when(titles.findWithEpisodesBySlug("kota")).thenReturn(Optional.of(draftMovie()));

        assertThatThrownBy(() -> service.publicDetail("kota")).isInstanceOf(NotFoundException.class);
    }
}

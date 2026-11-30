package com.reeldesk.watch;

import com.reeldesk.domain.Episode;
import com.reeldesk.domain.Role;
import com.reeldesk.domain.Title;
import com.reeldesk.domain.TitleStatus;
import com.reeldesk.repo.EpisodeRepository;
import com.reeldesk.security.JwtPrincipal;
import com.reeldesk.service.NotFoundException;
import com.reeldesk.web.dto.CatalogDtos.ContinueWatchingResponse;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.*;

class WatchProgressServiceTest {

    static final Instant NOW = Instant.parse("2026-11-30T12:00:00Z");
    static final JwtPrincipal VIEWER = new JwtPrincipal(7L, "v@example.com", Role.VIEWER);

    EpisodeRepository episodes = mock(EpisodeRepository.class);
    PlaybackEventPublisher publisher = mock(PlaybackEventPublisher.class);
    WatchHistoryClient history = mock(WatchHistoryClient.class);
    WatchProgressService service = new WatchProgressService(episodes, publisher, history,
            Clock.fixed(NOW, ZoneOffset.UTC));

    private static Episode episode(long id, long titleId, TitleStatus status) {
        Title title = mock(Title.class);
        when(title.getId()).thenReturn(titleId);
        when(title.getStatus()).thenReturn(status);
        when(title.getSlug()).thenReturn("title-" + titleId);
        when(title.getName()).thenReturn("Title " + titleId);
        Episode e = mock(Episode.class);
        when(e.getId()).thenReturn(id);
        when(e.getTitle()).thenReturn(title);
        when(e.getName()).thenReturn("Episode " + id);
        when(e.getDurationSeconds()).thenReturn(1800);
        return e;
    }

    @Test
    void publishesEventWithPositionClampedToDuration() {
        Episode e = episode(100, 10, TitleStatus.PUBLISHED);
        when(episodes.findWithTitleById(100L)).thenReturn(Optional.of(e));

        service.recordProgress(100L, VIEWER, 99_999);

        ArgumentCaptor<PlaybackEvent> sent = ArgumentCaptor.forClass(PlaybackEvent.class);
        verify(publisher).publish(sent.capture());
        assertThat(sent.getValue()).satisfies(ev -> {
            assertThat(ev.userId()).isEqualTo(7);
            assertThat(ev.titleId()).isEqualTo(10);
            assertThat(ev.positionSeconds()).isEqualTo(1800);
            assertThat(ev.durationSeconds()).isEqualTo(1800);
            assertThat(ev.occurredAt()).isEqualTo(NOW);
            assertThat(ev.eventId()).isNotBlank();
        });
    }

    @Test
    void viewerCannotReportProgressOnDraft() {
        Episode e = episode(100, 10, TitleStatus.DRAFT);
        when(episodes.findWithTitleById(100L)).thenReturn(Optional.of(e));

        assertThatThrownBy(() -> service.recordProgress(100L, VIEWER, 10)).isInstanceOf(NotFoundException.class);
        verifyNoInteractions(publisher);
    }

    @Test
    void continueWatchingJoinsCatalogDataAndDropsUnpublishedEpisodes() {
        when(history.continueWatching(7, 10)).thenReturn(new WatchHistoryClient.Result(List.of(
                new WatchHistoryClient.Progress(100, 10, 900, 1800, NOW),
                new WatchHistoryClient.Progress(200, 20, 60, 1800, NOW.minusSeconds(60)),
                new WatchHistoryClient.Progress(300, 30, 60, 1800, NOW.minusSeconds(90))), false));
        Episode live = episode(100, 10, TitleStatus.PUBLISHED);
        Episode archived = episode(200, 20, TitleStatus.ARCHIVED);
        when(episodes.findWithTitleByIdIn(anyCollection())).thenReturn(List.of(live, archived)); // 300 was deleted

        ContinueWatchingResponse res = service.continueWatching(VIEWER, 10);

        assertThat(res.degraded()).isFalse();
        assertThat(res.items()).singleElement().satisfies(i -> {
            assertThat(i.titleName()).isEqualTo("Title 10");
            assertThat(i.percentWatched()).isEqualTo(50);
        });
    }

    @Test
    void degradedAnalyticsYieldsEmptyRowWithoutTouchingTheDatabase() {
        when(history.continueWatching(7, 10)).thenReturn(WatchHistoryClient.Result.unavailable());

        ContinueWatchingResponse res = service.continueWatching(VIEWER, 10);

        assertThat(res.degraded()).isTrue();
        assertThat(res.items()).isEmpty();
        verifyNoInteractions(episodes);
    }
}

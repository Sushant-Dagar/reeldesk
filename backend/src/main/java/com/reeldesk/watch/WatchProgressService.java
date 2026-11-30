package com.reeldesk.watch;

import com.reeldesk.domain.Episode;
import com.reeldesk.domain.TitleStatus;
import com.reeldesk.repo.EpisodeRepository;
import com.reeldesk.security.JwtPrincipal;
import com.reeldesk.service.NotFoundException;
import com.reeldesk.web.dto.CatalogDtos.ContinueWatchingItem;
import com.reeldesk.web.dto.CatalogDtos.ContinueWatchingResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class WatchProgressService {

    private final EpisodeRepository episodes;
    private final PlaybackEventPublisher publisher;
    private final WatchHistoryClient history;
    private final Clock clock;

    public WatchProgressService(EpisodeRepository episodes, PlaybackEventPublisher publisher,
                                WatchHistoryClient history, Clock clock) {
        this.episodes = episodes;
        this.publisher = publisher;
        this.history = history;
        this.clock = clock;
    }

    /** Player heartbeat. Same visibility rule as playback: viewers only report on published titles. */
    @Transactional(readOnly = true)
    public void recordProgress(Long episodeId, JwtPrincipal viewer, int positionSeconds) {
        Episode episode = episodes.findWithTitleById(episodeId)
                .orElseThrow(() -> new NotFoundException("Episode not found"));
        if (episode.getTitle().getStatus() != TitleStatus.PUBLISHED && !viewer.role().isStaff()) {
            throw new NotFoundException("Episode not found");
        }
        int duration = episode.getDurationSeconds();
        publisher.publish(new PlaybackEvent(UUID.randomUUID().toString(), viewer.userId(),
                episode.getTitle().getId(), episode.getId(), Math.min(positionSeconds, duration), duration,
                clock.instant()));
    }

    /**
     * Positions come from analytics (MongoDB); names and posters come from our own MySQL in one
     * batched query. Episodes that were unpublished or deleted since they were watched drop out.
     */
    @Transactional(readOnly = true)
    public ContinueWatchingResponse continueWatching(JwtPrincipal viewer, int limit) {
        WatchHistoryClient.Result result = history.continueWatching(viewer.userId(), Math.max(1, Math.min(limit, 50)));
        if (result.items().isEmpty()) {
            return new ContinueWatchingResponse(List.of(), result.degraded());
        }
        Map<Long, Episode> byId = episodes.findWithTitleByIdIn(
                        result.items().stream().map(WatchHistoryClient.Progress::episodeId).toList())
                .stream().collect(Collectors.toMap(Episode::getId, Function.identity()));
        List<ContinueWatchingItem> items = result.items().stream()
                .filter(p -> byId.containsKey(p.episodeId()))
                .filter(p -> byId.get(p.episodeId()).getTitle().getStatus() == TitleStatus.PUBLISHED)
                .map(p -> {
                    Episode e = byId.get(p.episodeId());
                    int percent = p.durationSeconds() == 0 ? 0 : (int) (100L * p.positionSeconds() / p.durationSeconds());
                    return new ContinueWatchingItem(e.getId(), e.getName(), e.getSeasonNumber(), e.getEpisodeNumber(),
                            e.getTitle().getSlug(), e.getTitle().getName(), e.getTitle().getPosterUrl(),
                            p.positionSeconds(), p.durationSeconds(), percent, p.updatedAt());
                })
                .toList();
        return new ContinueWatchingResponse(items, result.degraded());
    }
}

package com.reeldesk.analytics;

import com.reeldesk.analytics.events.PlaybackEvent;
import com.reeldesk.analytics.history.TrendingTitle;
import com.reeldesk.analytics.history.WatchHistoryService;
import com.reeldesk.analytics.history.WatchHistoryService.Outcome;
import com.reeldesk.analytics.history.WatchProgressDocument;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.data.mongo.DataMongoTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Runs against a real MongoDB, because the stale-event logic depends on Mongo's upsert + unique _id behaviour. */
@DataMongoTest
@Import({WatchHistoryService.class, WatchHistoryServiceTest.Config.class})
class WatchHistoryServiceTest {

    static final Instant NOW = Instant.parse("2026-11-30T12:00:00Z");

    @TestConfiguration
    static class Config {
        @Bean MeterRegistry meterRegistry() { return new SimpleMeterRegistry(); }
        @Bean Clock clock() { return Clock.fixed(NOW, ZoneOffset.UTC); }
    }

    @Autowired WatchHistoryService service;
    @Autowired MongoTemplate mongo;
    @Autowired MeterRegistry meters;

    @BeforeEach
    void clean() {
        mongo.dropCollection(WatchProgressDocument.class);
    }

    private static PlaybackEvent event(long user, long title, long episode, int position, Instant at) {
        return new PlaybackEvent(UUID.randomUUID().toString(), user, title, episode, position, 1000, at);
    }

    @Test
    void newerEventMovesPositionForward() {
        assertThat(service.record(event(1, 10, 100, 100, NOW.minusSeconds(60)))).isEqualTo(Outcome.APPLIED);
        assertThat(service.record(event(1, 10, 100, 300, NOW))).isEqualTo(Outcome.APPLIED);

        assertThat(service.continueWatching(1, 10)).singleElement()
                .satisfies(d -> assertThat(d.positionSeconds()).isEqualTo(300));
    }

    @Test
    void outOfOrderOrReplayedEventIsIgnored() {
        PlaybackEvent latest = event(1, 10, 100, 500, NOW);
        service.record(latest);

        assertThat(service.record(event(1, 10, 100, 200, NOW.minusSeconds(30)))).isEqualTo(Outcome.STALE);
        assertThat(service.record(latest)).isEqualTo(Outcome.STALE);  // redelivery of the same event

        assertThat(service.continueWatching(1, 10)).singleElement()
                .satisfies(d -> assertThat(d.positionSeconds()).isEqualTo(500));
        assertThat(meters.counter("analytics.events.processed", "outcome", "stale").count()).isEqualTo(2.0);
    }

    @Test
    void continueWatchingSkipsFinishedEpisodesAndIsNewestFirst() {
        service.record(event(1, 10, 100, 120, NOW.minusSeconds(300)));
        service.record(event(1, 11, 200, 400, NOW.minusSeconds(100)));
        service.record(event(1, 12, 300, 990, NOW));            // 99% watched -> completed
        service.record(event(2, 10, 100, 50, NOW));             // another user

        List<WatchProgressDocument> rows = service.continueWatching(1, 10);
        assertThat(rows).extracting(WatchProgressDocument::episodeId).containsExactly(200L, 100L);
        assertThat(service.continueWatching(1, 1)).hasSize(1);
    }

    @Test
    void trendingCountsDistinctViewersInsideTheWindow() {
        service.record(event(1, 10, 100, 10, NOW.minus(1, ChronoUnit.DAYS)));
        service.record(event(1, 10, 101, 10, NOW.minus(1, ChronoUnit.DAYS)));  // same viewer, 2nd episode
        service.record(event(2, 10, 100, 10, NOW.minus(2, ChronoUnit.DAYS)));
        service.record(event(3, 11, 200, 10, NOW.minus(1, ChronoUnit.HOURS)));
        service.record(event(4, 12, 300, 10, NOW.minus(20, ChronoUnit.DAYS))); // outside a 7-day window

        assertThat(service.trending(7, 10)).containsExactly(new TrendingTitle(10, 2), new TrendingTitle(11, 1));
    }
}

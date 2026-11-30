package com.reeldesk.analytics.history;

import com.reeldesk.analytics.events.PlaybackEvent;
import io.micrometer.core.instrument.MeterRegistry;
import org.bson.Document;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

@Service
public class WatchHistoryService {

    /** Watching at least 95% of an episode counts as finished; it leaves "continue watching". */
    static final double COMPLETED_RATIO = 0.95;

    public enum Outcome { APPLIED, STALE }

    private final MongoTemplate mongo;
    private final MeterRegistry meters;
    private final Clock clock;

    public WatchHistoryService(MongoTemplate mongo, MeterRegistry meters, Clock clock) {
        this.mongo = mongo;
        this.meters = meters;
        this.clock = clock;
    }

    /**
     * Idempotent, order-safe upsert: the filter only matches a document whose stored event time is
     * older than this event. If a newer document exists the upsert tries to insert a second document
     * with the same _id, Mongo rejects it with a duplicate-key error, and we treat the event as stale.
     */
    public Outcome record(PlaybackEvent e) {
        String id = WatchProgressDocument.key(e.userId(), e.episodeId());
        Query newerThanStored = Query.query(Criteria.where("_id").is(id).and("updatedAt").lt(e.occurredAt()));
        boolean completed = e.positionSeconds() >= e.durationSeconds() * COMPLETED_RATIO;
        Update update = new Update()
                .set("userId", e.userId())
                .set("titleId", e.titleId())
                .set("episodeId", e.episodeId())
                .set("positionSeconds", e.positionSeconds())
                .set("durationSeconds", e.durationSeconds())
                .set("completed", completed)
                .set("updatedAt", e.occurredAt())
                .set("lastEventId", e.eventId());
        Outcome outcome;
        try {
            mongo.findAndModify(newerThanStored, update, FindAndModifyOptions.options().upsert(true),
                    WatchProgressDocument.class);
            outcome = Outcome.APPLIED;
        } catch (DuplicateKeyException stale) {
            outcome = Outcome.STALE;
        }
        meters.counter("analytics.events.processed", "outcome", outcome.name().toLowerCase()).increment();
        return outcome;
    }

    /** Most recently watched, unfinished episodes for one user (served by the user_recent index). */
    public List<WatchProgressDocument> continueWatching(long userId, int limit) {
        Query q = Query.query(Criteria.where("userId").is(userId).and("completed").is(false))
                .with(Sort.by(Sort.Direction.DESC, "updatedAt"))
                .limit(clamp(limit, 1, 50));
        return mongo.find(q, WatchProgressDocument.class);
    }

    /** Titles ranked by distinct viewers over the last {@code days} days. */
    public List<TrendingTitle> trending(int days, int limit) {
        Date since = Date.from(clock.instant().minus(Duration.ofDays(clamp(days, 1, 30))));
        List<Document> pipeline = List.of(
                new Document("$match", new Document("updatedAt", new Document("$gte", since))),
                // one row per (title, viewer) so rewatching episodes does not inflate a title's count
                new Document("$group", new Document("_id", new Document("t", "$titleId").append("u", "$userId"))),
                new Document("$group", new Document("_id", "$_id.t").append("viewers", new Document("$sum", 1))),
                new Document("$sort", new Document("viewers", -1).append("_id", 1)),
                new Document("$limit", clamp(limit, 1, 50)));
        List<TrendingTitle> result = new ArrayList<>();
        mongo.getCollection(mongo.getCollectionName(WatchProgressDocument.class)).aggregate(pipeline)
                .forEach(d -> result.add(new TrendingTitle(((Number) d.get("_id")).longValue(),
                        ((Number) d.get("viewers")).longValue())));
        return result;
    }

    static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}

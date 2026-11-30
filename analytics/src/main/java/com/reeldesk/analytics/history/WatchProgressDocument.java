package com.reeldesk.analytics.history;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * One document per (user, episode), id {@code "<userId>:<episodeId>"}. Last write wins by
 * {@code updatedAt} (the event time, not the time we processed it), so replays and
 * out-of-order deliveries cannot move a viewer's position backwards.
 */
@Document("watch_progress")
@CompoundIndexes({
        @CompoundIndex(name = "user_recent", def = "{'userId': 1, 'completed': 1, 'updatedAt': -1}"),
        @CompoundIndex(name = "recent_title", def = "{'updatedAt': -1, 'titleId': 1}")
})
public record WatchProgressDocument(@Id String id, long userId, long titleId, long episodeId,
                                    int positionSeconds, int durationSeconds, boolean completed,
                                    Instant updatedAt, String lastEventId) {

    public static String key(long userId, long episodeId) {
        return userId + ":" + episodeId;
    }
}

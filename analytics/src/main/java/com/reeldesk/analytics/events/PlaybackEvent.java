package com.reeldesk.analytics.events;

import java.time.Instant;

/**
 * Wire format of a playback-progress event (JSON on the {@code reeldesk.playback-events} topic).
 * Events are keyed by user id, so all events of one viewer land on the same partition, in order.
 */
public record PlaybackEvent(String eventId, long userId, long titleId, long episodeId,
                            int positionSeconds, int durationSeconds, Instant occurredAt) {

    /** Rejects events that would corrupt the read model; such records go to the dead-letter topic. */
    public void validate() {
        if (eventId == null || eventId.isBlank()) throw new InvalidEventException("eventId is required");
        if (userId <= 0 || titleId <= 0 || episodeId <= 0) throw new InvalidEventException("ids must be positive");
        if (durationSeconds <= 0) throw new InvalidEventException("durationSeconds must be positive");
        if (positionSeconds < 0 || positionSeconds > durationSeconds)
            throw new InvalidEventException("positionSeconds must be within 0..durationSeconds");
        if (occurredAt == null) throw new InvalidEventException("occurredAt is required");
    }
}

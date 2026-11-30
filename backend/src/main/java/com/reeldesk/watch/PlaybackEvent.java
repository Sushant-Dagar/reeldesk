package com.reeldesk.watch;

import java.time.Instant;

/** JSON contract shared with the analytics service (topic {@code reeldesk.playback-events}, key = user id). */
public record PlaybackEvent(String eventId, long userId, long titleId, long episodeId,
                            int positionSeconds, int durationSeconds, Instant occurredAt) {
}

package com.reeldesk.watch;

import java.time.Instant;
import java.util.List;

public interface WatchHistoryClient {

    /**
     * @return the user's in-progress episodes, newest first; {@code degraded} is true when the
     *         analytics service could not be reached and an empty list was returned instead
     */
    Result continueWatching(long userId, int limit);

    record Progress(long episodeId, long titleId, int positionSeconds, int durationSeconds, Instant updatedAt) {
    }

    record Result(List<Progress> items, boolean degraded) {
        public static Result unavailable() {
            return new Result(List.of(), true);
        }
    }
}

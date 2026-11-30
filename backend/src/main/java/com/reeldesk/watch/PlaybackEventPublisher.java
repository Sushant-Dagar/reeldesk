package com.reeldesk.watch;

public interface PlaybackEventPublisher {

    /** Fire-and-forget: a lost progress update costs a few seconds of resume position, never a failed request. */
    void publish(PlaybackEvent event);
}

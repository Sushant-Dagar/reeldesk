package com.reeldesk.analytics.events;

/** A record that can never be processed; retrying it is pointless, so it is sent straight to the DLT. */
public class InvalidEventException extends RuntimeException {
    public InvalidEventException(String message) {
        super(message);
    }
}

package com.ticketing.event;

import com.ticketing.shared.ApiException;
import org.springframework.http.HttpStatus;

public class EventAlreadyStartedException extends ApiException {

    public EventAlreadyStartedException(Long eventId) {
        super(HttpStatus.CONFLICT, "EVENT_ALREADY_STARTED",
                "Event " + eventId + " has already started and can no longer be changed");
    }
}

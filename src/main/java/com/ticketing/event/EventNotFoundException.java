package com.ticketing.event;

import com.ticketing.shared.ApiException;
import org.springframework.http.HttpStatus;

public class EventNotFoundException extends ApiException {

    public EventNotFoundException(long eventId) {
        super(HttpStatus.NOT_FOUND, "EVENT_NOT_FOUND", "Event " + eventId + " does not exist");
    }
}

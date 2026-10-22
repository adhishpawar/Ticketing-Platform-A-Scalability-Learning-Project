package com.ticketing.event;

import com.ticketing.shared.ApiException;
import org.springframework.http.HttpStatus;

public class BookingClosedException extends ApiException {

    public BookingClosedException(Long eventId) {
        super(HttpStatus.CONFLICT, "BOOKING_CLOSED", "Event " + eventId + " has started; booking is closed");
    }
}

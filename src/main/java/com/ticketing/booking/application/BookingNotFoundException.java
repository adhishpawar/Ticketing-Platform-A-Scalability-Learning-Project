package com.ticketing.booking.application;

import com.ticketing.shared.ApiException;
import org.springframework.http.HttpStatus;

public class BookingNotFoundException extends ApiException {

    public BookingNotFoundException() {
        super(HttpStatus.NOT_FOUND, "BOOKING_NOT_FOUND", "No booking with this reference");
    }
}

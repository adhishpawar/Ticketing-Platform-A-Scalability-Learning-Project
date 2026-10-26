package com.ticketing.event;

import com.ticketing.shared.ApiException;
import org.springframework.http.HttpStatus;

public class VenueNotFoundException extends ApiException {

    public VenueNotFoundException(long venueId) {
        super(HttpStatus.NOT_FOUND, "VENUE_NOT_FOUND", "Venue " + venueId + " does not exist");
    }
}

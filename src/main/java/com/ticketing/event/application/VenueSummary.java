package com.ticketing.event.application;

import com.ticketing.event.domain.Venue;

public record VenueSummary(long id, String name, String city) {

    static VenueSummary of(Venue venue) {
        return new VenueSummary(venue.getId(), venue.getName(), venue.getCity());
    }
}

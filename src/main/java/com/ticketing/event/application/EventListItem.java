package com.ticketing.event.application;

import java.time.Instant;
import java.util.List;

import com.ticketing.event.domain.Event;
import com.ticketing.event.domain.EventPerformer;
import com.ticketing.shared.Money;

public record EventListItem(
        long id,
        String name,
        Instant startsAt,
        VenueSummary venue,
        List<String> performers,
        Money priceFrom,
        int ticketsAvailable) {

    static EventListItem of(Event event) {
        return new EventListItem(event.getId(), event.getName(), event.getStartsAt(),
                VenueSummary.of(event.getVenue()),
                event.getPerformers().stream().map(EventPerformer::getPerformer).map(p -> p.getName()).toList(),
                event.priceFrom(), event.ticketsAvailable());
    }
}

package com.ticketing.event.application;

import java.time.Instant;

import com.ticketing.event.domain.Event;
import com.ticketing.shared.Money;

public record EventDetails(
        long id,
        String name,
        String description,
        Instant startsAt,
        Money ticketPrice,
        int capacity,
        int ticketsAvailable,
        boolean bookable) {

    static EventDetails of(Event event, Instant now) {
        return new EventDetails(event.getId(), event.getName(), event.getDescription(), event.getStartsAt(),
                event.getTicketPrice(), event.getCapacity(), event.ticketsAvailable(), event.isBookable(now));
    }
}

package com.ticketing.event.application;

import java.time.Instant;

import com.ticketing.event.domain.Event;
import com.ticketing.shared.Money;

public record EventListItem(long id, String name, Instant startsAt, Money ticketPrice, int ticketsAvailable) {

    static EventListItem of(Event event) {
        return new EventListItem(event.getId(), event.getName(), event.getStartsAt(), event.getTicketPrice(),
                event.ticketsAvailable());
    }
}

package com.ticketing.event;

import com.ticketing.shared.Money;

/** Tickets taken from an event's capacity, with the unit price at the moment of reservation. */
public record TicketReservation(EventSummary event, int quantity, Money unitPrice) {
}

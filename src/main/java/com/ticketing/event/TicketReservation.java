package com.ticketing.event;

import com.ticketing.shared.Money;

/** Tickets taken from a price tier's capacity, with the unit price at the moment of reservation. */
public record TicketReservation(EventSummary event, TierSummary tier, int quantity, Money unitPrice) {
}

package com.ticketing.event.domain;

/** One performer's name on one event's bill. A read model for lists: no entity, so nothing can lazy-load. */
public record PerformerOnBill(long eventId, String name) {
}

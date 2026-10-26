package com.ticketing.event;

/** The part of a price tier other modules may show next to their own data. */
public record TierSummary(long id, String name) {
}

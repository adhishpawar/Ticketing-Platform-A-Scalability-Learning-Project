package com.ticketing.event;

import java.time.Instant;

/** The part of an event other modules may show next to their own data. */
public record EventSummary(long id, String name, Instant startsAt) {
}

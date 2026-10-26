package com.ticketing.event.domain;

import com.ticketing.shared.Money;

/** The requested state of one price tier; {@code id} is null for a tier that does not exist yet. */
public record TierSpec(Long id, String name, Money price, int capacity) {
}

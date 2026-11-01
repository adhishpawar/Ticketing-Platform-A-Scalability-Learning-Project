package com.ticketing.event.application;

import com.ticketing.event.domain.PriceTier;
import com.ticketing.shared.Money;

public record TierDetails(long id, String name, Money price, int capacity, int ticketsAvailable) {

    static TierDetails of(PriceTier tier) {
        return new TierDetails(tier.getId(), tier.getName(), tier.getPrice(), tier.getCapacity(),
                tier.ticketsAvailable());
    }
}

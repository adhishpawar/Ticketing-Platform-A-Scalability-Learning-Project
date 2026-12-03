package com.ticketing.event.application;

import java.time.Instant;
import java.util.List;

import com.ticketing.event.domain.Event;
import com.ticketing.event.domain.EventPerformer;
import com.ticketing.shared.Money;

public record EventDetails(
        long id,
        String name,
        String description,
        Instant startsAt,
        VenueSummary venue,
        CategorySummary category,
        List<PerformerSummary> performers,
        List<TierDetails> tiers,
        Money priceFrom,
        int ticketsAvailable,
        boolean bookable) {

    static EventDetails of(Event event, Instant now) {
        return new EventDetails(event.getId(), event.getName(), event.getDescription(), event.getStartsAt(),
                VenueSummary.of(event.getVenue()), CategorySummary.of(event.getCategory()),
                event.getPerformers().stream().map(EventPerformer::getPerformer).map(PerformerSummary::of).toList(),
                event.getTiers().stream().map(TierDetails::of).toList(),
                event.priceFrom(), event.ticketsAvailable(), event.isBookable(now));
    }
}

package com.ticketing.event.application;

import java.time.Instant;
import java.util.List;

import com.ticketing.event.domain.Event;
import com.ticketing.event.domain.PriceTier;
import com.ticketing.shared.Money;

public record EventListItem(
        long id,
        String name,
        Instant startsAt,
        VenueSummary venue,
        CategorySummary category,
        List<String> performers,
        Money priceFrom,
        int ticketsAvailable) {

    /**
     * Built from data the caller has already loaded for the whole page: the event with its venue and category,
     * the event's tiers, and its performers' names in billing order. It must not touch
     * {@code event.getTiers()} or {@code event.getPerformers()}: each would be one more statement
     * per event (issue #9). {@link EventListAssembler} is the only caller.
     */
    static EventListItem of(Event event, List<PriceTier> tiers, List<String> performerNames) {
        return new EventListItem(event.getId(), event.getName(), event.getStartsAt(),
                VenueSummary.of(event.getVenue()), CategorySummary.of(event.getCategory()), performerNames,
                PriceTier.lowestPrice(tiers), PriceTier.totalAvailable(tiers));
    }
}

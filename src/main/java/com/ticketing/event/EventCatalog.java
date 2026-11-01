package com.ticketing.event;

import com.ticketing.event.infrastructure.EventRepository;
import com.ticketing.event.infrastructure.PriceTierRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Public read contract: event and tier summaries for other modules. */
@Service
public class EventCatalog {

    private final EventRepository events;
    private final PriceTierRepository tiers;

    EventCatalog(EventRepository events, PriceTierRepository tiers) {
        this.events = events;
        this.tiers = tiers;
    }

    @Transactional(readOnly = true)
    public EventSummary summary(long eventId) {
        return events.findById(eventId)
                .map(event -> new EventSummary(event.getId(), event.getName(), event.getStartsAt()))
                .orElseThrow(() -> new EventNotFoundException(eventId));
    }

    @Transactional(readOnly = true)
    public TierSummary tier(long tierId) {
        return tiers.findById(tierId)
                .map(tier -> new TierSummary(tier.getId(), tier.getName()))
                .orElseThrow(() -> new TierNotFoundException(tierId));
    }
}

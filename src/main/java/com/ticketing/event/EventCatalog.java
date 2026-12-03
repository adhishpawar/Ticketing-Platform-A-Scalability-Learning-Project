package com.ticketing.event;

import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;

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

    /** Summaries of many events in one statement (a page of bookings), keyed by event id. */
    @Transactional(readOnly = true)
    public Map<Long, EventSummary> summaries(Collection<Long> eventIds) {
        if (eventIds.isEmpty()) {
            return Map.of();
        }
        return events.findAllById(eventIds).stream()
                .collect(Collectors.toMap(e -> e.getId(), e -> new EventSummary(e.getId(), e.getName(), e.getStartsAt())));
    }

    /** Summaries of many tiers in one statement, keyed by tier id. */
    @Transactional(readOnly = true)
    public Map<Long, TierSummary> tiers(Collection<Long> tierIds) {
        if (tierIds.isEmpty()) {
            return Map.of();
        }
        return tiers.findAllById(tierIds).stream()
                .collect(Collectors.toMap(t -> t.getId(), t -> new TierSummary(t.getId(), t.getName())));
    }

    @Transactional(readOnly = true)
    public TierSummary tier(long tierId) {
        return tiers.findById(tierId)
                .map(tier -> new TierSummary(tier.getId(), tier.getName()))
                .orElseThrow(() -> new TierNotFoundException(tierId));
    }
}

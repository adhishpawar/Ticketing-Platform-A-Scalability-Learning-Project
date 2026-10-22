package com.ticketing.event;

import com.ticketing.event.infrastructure.EventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Public read contract: event summaries for other modules. */
@Service
public class EventCatalog {

    private final EventRepository events;

    EventCatalog(EventRepository events) {
        this.events = events;
    }

    @Transactional(readOnly = true)
    public EventSummary summary(long eventId) {
        return events.findById(eventId)
                .map(event -> new EventSummary(event.getId(), event.getName(), event.getStartsAt()))
                .orElseThrow(() -> new EventNotFoundException(eventId));
    }
}

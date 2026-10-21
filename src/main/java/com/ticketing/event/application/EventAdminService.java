package com.ticketing.event.application;

import java.time.Clock;
import java.time.Instant;

import com.ticketing.event.EventNotFoundException;
import com.ticketing.event.domain.Event;
import com.ticketing.event.infrastructure.EventRepository;
import com.ticketing.shared.Money;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EventAdminService {

    public record EventDraft(String name, String description, Instant startsAt, int capacity, Money ticketPrice) {
    }

    private final EventRepository events;
    private final Clock clock;

    EventAdminService(EventRepository events, Clock clock) {
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public EventDetails create(EventDraft draft) {
        Instant now = clock.instant();
        Event event = new Event(draft.name(), draft.description(), draft.startsAt(), draft.capacity(),
                draft.ticketPrice(), now);
        return EventDetails.of(events.save(event), now);
    }

    /** Locks the event row so a capacity change cannot interleave with a booking. */
    @Transactional
    public EventDetails update(long eventId, EventDraft draft) {
        Instant now = clock.instant();
        Event event = events.findByIdForUpdate(eventId).orElseThrow(() -> new EventNotFoundException(eventId));
        event.update(draft.name(), draft.description(), draft.startsAt(), draft.capacity(), draft.ticketPrice(), now);
        return EventDetails.of(event, now);
    }
}

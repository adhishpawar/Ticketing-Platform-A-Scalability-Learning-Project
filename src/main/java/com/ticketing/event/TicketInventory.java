package com.ticketing.event;

import java.time.Clock;

import com.ticketing.event.domain.Event;
import com.ticketing.event.infrastructure.EventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Public contract for taking tickets from an event's capacity.
 *
 * <p>Concurrency control (docs/02-stage-1-plan.md §6.1): the event row is locked with
 * {@code SELECT ... FOR UPDATE} before the capacity check, so concurrent reservations for the same
 * event are applied one after another. The lock is held until the caller's transaction commits,
 * which is why the caller must already have one ({@link Propagation#MANDATORY}): the reservation
 * and whatever the caller records with it commit or roll back together.
 */
@Service
public class TicketInventory {

    private final EventRepository events;
    private final Clock clock;

    TicketInventory(EventRepository events, Clock clock) {
        this.events = events;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public TicketReservation reserve(long eventId, int quantity) {
        Event event = events.findByIdForUpdate(eventId).orElseThrow(() -> new EventNotFoundException(eventId));
        event.reserve(quantity, clock.instant());
        return new TicketReservation(
                new EventSummary(event.getId(), event.getName(), event.getStartsAt()),
                quantity,
                event.getTicketPrice());
    }
}

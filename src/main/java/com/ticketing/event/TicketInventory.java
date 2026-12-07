package com.ticketing.event;

import java.time.Clock;

import com.ticketing.event.domain.PriceTier;
import com.ticketing.event.infrastructure.EventRepository;
import com.ticketing.event.infrastructure.PriceTierRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Public contract for taking tickets from a price tier's capacity.
 *
 * <p>Concurrency control (docs/02-stage-1-plan.md §6.1, moved to the tier in Stage 2): the tier row
 * is locked with {@code SELECT ... FOR NO KEY UPDATE} before the capacity check, so concurrent reservations
 * for the same tier are applied one after another, while different tiers of an event do not wait
 * for each other. The lock is held until the caller's transaction commits, which is why the caller
 * must already have one ({@link Propagation#MANDATORY}): the reservation and whatever the caller
 * records with it commit or roll back together.
 */
@Service
public class TicketInventory {

    private final PriceTierRepository tiers;
    private final EventRepository events;
    private final Clock clock;

    TicketInventory(PriceTierRepository tiers, EventRepository events, Clock clock) {
        this.tiers = tiers;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public TicketReservation reserve(long eventId, long tierId, int quantity) {
        PriceTier tier = tiers.findByIdAndEventIdForUpdate(tierId, eventId).orElseThrow(() ->
                events.existsById(eventId) ? new TierNotFoundException(tierId) : new EventNotFoundException(eventId));
        tier.reserve(quantity, clock.instant());
        return new TicketReservation(
                new EventSummary(eventId, tier.getEvent().getName(), tier.getEvent().getStartsAt()),
                new TierSummary(tier.getId(), tier.getName()),
                quantity,
                tier.getPrice());
    }
}

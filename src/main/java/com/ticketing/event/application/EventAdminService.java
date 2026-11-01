package com.ticketing.event.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.ticketing.event.EventNotFoundException;
import com.ticketing.event.PerformerNotFoundException;
import com.ticketing.event.VenueNotFoundException;
import com.ticketing.event.domain.Event;
import com.ticketing.event.domain.Performer;
import com.ticketing.event.domain.TierSpec;
import com.ticketing.event.domain.Venue;
import com.ticketing.event.infrastructure.EventRepository;
import com.ticketing.event.infrastructure.PerformerRepository;
import com.ticketing.event.infrastructure.PriceTierRepository;
import com.ticketing.event.infrastructure.VenueRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EventAdminService {

    /** {@code performerIds} is the bill order. */
    public record EventDraft(String name, String description, Instant startsAt, long venueId,
                             List<Long> performerIds, List<TierSpec> tiers) {
    }

    private final EventRepository events;
    private final PriceTierRepository tiers;
    private final VenueRepository venues;
    private final PerformerRepository performers;
    private final Clock clock;

    EventAdminService(EventRepository events, PriceTierRepository tiers, VenueRepository venues,
                      PerformerRepository performers, Clock clock) {
        this.events = events;
        this.tiers = tiers;
        this.venues = venues;
        this.performers = performers;
        this.clock = clock;
    }

    @Transactional
    public VenueSummary createVenue(String name, String city) {
        return VenueSummary.of(venues.save(new Venue(name, city, clock.instant())));
    }

    @Transactional
    public PerformerSummary createPerformer(String name) {
        return PerformerSummary.of(performers.save(new Performer(name, clock.instant())));
    }

    @Transactional
    public EventDetails create(EventDraft draft) {
        Instant now = clock.instant();
        Event event = new Event(draft.name(), draft.description(), draft.startsAt(), venue(draft.venueId()),
                bill(draft.performerIds()), draft.tiers(), now);
        return EventDetails.of(events.saveAndFlush(event), now);
    }

    /**
     * Locks the event's tier rows first, so a capacity change cannot interleave with a booking and
     * the sold counts it validates against are the committed ones.
     */
    @Transactional
    public EventDetails update(long eventId, EventDraft draft) {
        Instant now = clock.instant();
        tiers.lockAllByEventId(eventId);
        Event event = events.findById(eventId).orElseThrow(() -> new EventNotFoundException(eventId));
        event.update(draft.name(), draft.description(), draft.startsAt(), venue(draft.venueId()),
                bill(draft.performerIds()), draft.tiers(), now);
        events.flush(); // new tiers get their ids on insert, which the response shows
        return EventDetails.of(event, now);
    }

    private Venue venue(long venueId) {
        return venues.findById(venueId).orElseThrow(() -> new VenueNotFoundException(venueId));
    }

    /** The performers in the requested order; unknown ids are reported together. */
    private List<Performer> bill(List<Long> performerIds) {
        Map<Long, Performer> found = performers.findAllById(performerIds).stream()
                .collect(Collectors.toMap(Performer::getId, Function.identity()));
        List<Long> missing = performerIds.stream().filter(id -> !found.containsKey(id)).distinct().toList();
        if (!missing.isEmpty()) {
            throw new PerformerNotFoundException(missing);
        }
        return performerIds.stream().map(found::get).toList();
    }
}

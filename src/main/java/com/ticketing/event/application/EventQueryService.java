package com.ticketing.event.application;

import java.time.Clock;

import com.ticketing.event.EventNotFoundException;
import com.ticketing.event.VenueNotFoundException;
import com.ticketing.event.infrastructure.EventRepository;
import com.ticketing.event.infrastructure.VenueRepository;
import com.ticketing.shared.PageResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class EventQueryService {

    private final EventRepository events;
    private final VenueRepository venues;
    private final EventListAssembler listAssembler;
    private final Clock clock;

    EventQueryService(EventRepository events, VenueRepository venues, EventListAssembler listAssembler, Clock clock) {
        this.events = events;
        this.venues = venues;
        this.listAssembler = listAssembler;
        this.clock = clock;
    }

    public PageResponse<EventListItem> upcoming(int page, int size) {
        return listAssembler.assemble(events.findUpcomingWithVenue(clock.instant(), PageRequest.of(page, size)));
    }

    public PageResponse<EventListItem> upcomingAtVenue(long venueId, int page, int size) {
        if (!venues.existsById(venueId)) {
            throw new VenueNotFoundException(venueId);
        }
        return listAssembler.assemble(
                events.findUpcomingAtVenueWithVenue(venueId, clock.instant(), PageRequest.of(page, size)));
    }

    public EventDetails get(long eventId) {
        return events.findById(eventId)
                .map(event -> EventDetails.of(event, clock.instant()))
                .orElseThrow(() -> new EventNotFoundException(eventId));
    }

    public PageResponse<VenueSummary> venues(int page, int size) {
        return PageResponse.of(venues.findAll(PageRequest.of(page, size, org.springframework.data.domain.Sort.by("name", "id"))),
                VenueSummary::of);
    }
}

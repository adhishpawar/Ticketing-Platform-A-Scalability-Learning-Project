package com.ticketing.event.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.ticketing.event.EventNotFoundException;
import com.ticketing.event.VenueNotFoundException;
import com.ticketing.event.domain.Event;
import com.ticketing.event.infrastructure.EventRepository;
import com.ticketing.event.infrastructure.EventSearchRepository;
import com.ticketing.event.infrastructure.VenueRepository;
import com.ticketing.shared.PageResponse;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class EventQueryService {

    private final EventRepository events;
    private final VenueRepository venues;
    private final EventListAssembler listAssembler;
    private final EventSearchRepository search;
    private final Clock clock;

    EventQueryService(EventRepository events, VenueRepository venues, EventListAssembler listAssembler,
                      EventSearchRepository search, Clock clock) {
        this.events = events;
        this.venues = venues;
        this.listAssembler = listAssembler;
        this.search = search;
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

    /** Popularity counts tickets booked in this window (docs/06-stage-3-plan.md, S3-D3). */
    static final Duration POPULARITY_WINDOW = Duration.ofDays(30);

    /**
     * Upcoming events matching the filters. One query finds the page's ids in the requested order,
     * one counts the matches, and the page is then loaded and assembled exactly like the lists.
     */
    public PageResponse<EventListItem> search(EventSearch criteria, int page, int size) {
        Instant now = clock.instant();
        EventSearchRepository.IdPage ids = search.search(criteria.city(), criteria.from(), criteria.to(),
                criteria.categoryId(), criteria.sort() == EventSearch.Sort.POPULARITY,
                now, now.minus(POPULARITY_WINDOW), page, size);
        List<Event> ordered = List.of();
        if (!ids.ids().isEmpty()) {
            Map<Long, Event> byId = events.findWithVenueAndCategoryByIds(ids.ids()).stream()
                    .collect(Collectors.toMap(Event::getId, Function.identity()));
            ordered = ids.ids().stream().map(byId::get).toList();
        }
        return listAssembler.assemble(new PageImpl<>(ordered, PageRequest.of(page, size), ids.total()));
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

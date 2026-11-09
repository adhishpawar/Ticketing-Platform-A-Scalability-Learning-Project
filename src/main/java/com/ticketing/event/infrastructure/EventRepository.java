package com.ticketing.event.infrastructure;

import java.time.Instant;

import com.ticketing.event.domain.Event;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface EventRepository extends JpaRepository<Event, Long> {

    Page<Event> findByStartsAtAfterOrderByStartsAtAsc(Instant now, Pageable pageable);

    Page<Event> findByVenueIdAndStartsAtAfterOrderByStartsAtAsc(Long venueId, Instant now, Pageable pageable);

    /**
     * Upcoming events, soonest first, each with its venue loaded in the same statement. Fetching the
     * to-one venue does not disturb paging (a collection fetch would). The count query is explicit
     * because a fetch join cannot be counted.
     */
    @Query(value = """
            select e from Event e join fetch e.venue
            where e.startsAt > :now
            order by e.startsAt asc
            """,
            countQuery = "select count(e) from Event e where e.startsAt > :now")
    Page<Event> findUpcomingWithVenue(Instant now, Pageable pageable);

    /** The same for one venue's events. */
    @Query(value = """
            select e from Event e join fetch e.venue
            where e.venue.id = :venueId and e.startsAt > :now
            order by e.startsAt asc
            """,
            countQuery = "select count(e) from Event e where e.venue.id = :venueId and e.startsAt > :now")
    Page<Event> findUpcomingAtVenueWithVenue(Long venueId, Instant now, Pageable pageable);
}

package com.ticketing.event.infrastructure;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

import com.ticketing.event.domain.Event;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface EventRepository extends JpaRepository<Event, Long> {

    /**
     * Upcoming events, soonest first, each with its venue and category loaded in the same statement.
     * Fetching to-one associations does not disturb paging (a collection fetch would). The count query is explicit
     * because a fetch join cannot be counted.
     */
    @Query(value = """
            select e from Event e join fetch e.venue join fetch e.category
            where e.startsAt > :now
            order by e.startsAt asc
            """,
            countQuery = "select count(e) from Event e where e.startsAt > :now")
    Page<Event> findUpcomingWithVenue(Instant now, Pageable pageable);

    /** Events by id with venue and category, in no particular order (search loads its page this way). */
    @Query("select e from Event e join fetch e.venue join fetch e.category where e.id in :ids")
    List<Event> findWithVenueAndCategoryByIds(Collection<Long> ids);

    /** The same for one venue's events. */
    @Query(value = """
            select e from Event e join fetch e.venue join fetch e.category
            where e.venue.id = :venueId and e.startsAt > :now
            order by e.startsAt asc
            """,
            countQuery = "select count(e) from Event e where e.venue.id = :venueId and e.startsAt > :now")
    Page<Event> findUpcomingAtVenueWithVenue(Long venueId, Instant now, Pageable pageable);
}

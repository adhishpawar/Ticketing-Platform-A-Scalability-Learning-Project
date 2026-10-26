package com.ticketing.event.infrastructure;

import java.time.Instant;

import com.ticketing.event.domain.Event;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventRepository extends JpaRepository<Event, Long> {

    Page<Event> findByStartsAtAfterOrderByStartsAtAsc(Instant now, Pageable pageable);

    Page<Event> findByVenueIdAndStartsAtAfterOrderByStartsAtAsc(Long venueId, Instant now, Pageable pageable);
}

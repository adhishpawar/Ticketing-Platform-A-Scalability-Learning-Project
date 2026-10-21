package com.ticketing.event.infrastructure;

import java.time.Instant;
import java.util.Optional;

import com.ticketing.event.domain.Event;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface EventRepository extends JpaRepository<Event, Long> {

    Page<Event> findByStartsAtAfterOrderByStartsAtAsc(Instant now, Pageable pageable);

    /** {@code SELECT ... FOR UPDATE}: every write to an event row goes through this lock. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Event e where e.id = :id")
    Optional<Event> findByIdForUpdate(Long id);
}

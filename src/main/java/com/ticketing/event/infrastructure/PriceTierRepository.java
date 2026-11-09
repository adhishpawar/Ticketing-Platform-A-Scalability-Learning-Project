package com.ticketing.event.infrastructure;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import com.ticketing.event.domain.PriceTier;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface PriceTierRepository extends JpaRepository<PriceTier, Long> {

    /** Locks one tier row ({@code FOR NO KEY UPDATE} with Hibernate 7): every booking goes through this lock. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from PriceTier t where t.id = :tierId and t.event.id = :eventId")
    Optional<PriceTier> findByIdAndEventIdForUpdate(Long tierId, Long eventId);

    /**
     * Locks all tiers of an event, in id order. Admin updates call this before loading the event's
     * tiers so they see the committed sold counts and cannot interleave with a booking.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from PriceTier t where t.event.id = :eventId order by t.id")
    List<PriceTier> lockAllByEventId(Long eventId);

    /**
     * The tiers of several events in one statement (a list page), ordered by event, then tier order.
     * Not locked: this is for reading. {@code eventIds} must not be empty (callers skip the query for
     * an empty page).
     */
    @Query("select t from PriceTier t where t.event.id in :eventIds order by t.event.id, t.sortOrder, t.id")
    List<PriceTier> findByEventIds(Collection<Long> eventIds);
}

package com.ticketing.event.infrastructure;

import java.util.Collection;
import java.util.List;

import com.ticketing.event.domain.EventPerformer;
import com.ticketing.event.domain.EventPerformerId;
import com.ticketing.event.domain.PerformerOnBill;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface EventPerformerRepository extends JpaRepository<EventPerformer, EventPerformerId> {

    /**
     * The bills of several events in one statement, performer names included: ordered by event, then
     * billing order. {@code eventIds} must not be empty (callers skip the query for an empty page).
     */
    @Query("""
            select new com.ticketing.event.domain.PerformerOnBill(ep.event.id, p.name)
            from EventPerformer ep join ep.performer p
            where ep.event.id in :eventIds
            order by ep.event.id, ep.billingOrder
            """)
    List<PerformerOnBill> findBillsByEventIds(Collection<Long> eventIds);
}

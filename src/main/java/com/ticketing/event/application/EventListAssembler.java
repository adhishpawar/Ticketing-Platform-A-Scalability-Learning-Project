package com.ticketing.event.application;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.ticketing.event.domain.Event;
import com.ticketing.event.domain.PerformerOnBill;
import com.ticketing.event.domain.PriceTier;
import com.ticketing.event.infrastructure.EventPerformerRepository;
import com.ticketing.event.infrastructure.PriceTierRepository;
import com.ticketing.shared.PageResponse;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

/**
 * Turns a page of events (venues already loaded) into list items with a fixed number of
 * statements, whatever the page size: one query for the page's tiers and one for its performers,
 * grouped by event id here. Used by every list endpoint, so they cannot drift apart (issue #9).
 */
@Component
class EventListAssembler {

    private final PriceTierRepository tiers;
    private final EventPerformerRepository bills;

    EventListAssembler(PriceTierRepository tiers, EventPerformerRepository bills) {
        this.tiers = tiers;
        this.bills = bills;
    }

    /** Keeps the page's own order and paging metadata. An empty page runs no further queries. */
    PageResponse<EventListItem> assemble(Page<Event> page) {
        if (page.isEmpty()) {
            return PageResponse.of(page, event -> null);   // no content, so the mapper is never called
        }
        List<Long> eventIds = page.getContent().stream().map(Event::getId).toList();
        Map<Long, List<PriceTier>> tiersByEvent = tiers.findByEventIds(eventIds).stream()
                .collect(Collectors.groupingBy(tier -> tier.getEvent().getId()));
        Map<Long, List<String>> performersByEvent = bills.findBillsByEventIds(eventIds).stream()
                .collect(Collectors.groupingBy(PerformerOnBill::eventId,
                        Collectors.mapping(PerformerOnBill::name, Collectors.toList())));
        return PageResponse.of(page, event -> EventListItem.of(event,
                tiersByEvent.getOrDefault(event.getId(), List.of()),
                performersByEvent.getOrDefault(event.getId(), List.of())));
    }
}

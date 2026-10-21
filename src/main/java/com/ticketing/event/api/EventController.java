package com.ticketing.event.api;

import com.ticketing.event.application.EventDetails;
import com.ticketing.event.application.EventListItem;
import com.ticketing.event.application.EventQueryService;
import com.ticketing.shared.PageResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/events")
class EventController {

    private final EventQueryService queries;

    EventController(EventQueryService queries) {
        this.queries = queries;
    }

    /** Upcoming events, soonest first. */
    @GetMapping
    PageResponse<EventListItem> upcoming(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return queries.upcoming(page, size);
    }

    @GetMapping("/{eventId}")
    EventDetails get(@PathVariable long eventId) {
        return queries.get(eventId);
    }
}

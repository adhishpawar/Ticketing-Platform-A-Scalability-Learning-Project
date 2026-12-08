package com.ticketing.event.api;

import java.time.LocalDate;

import com.ticketing.event.application.EventDetails;
import com.ticketing.event.application.EventListItem;
import com.ticketing.event.application.EventQueryService;
import com.ticketing.event.application.EventSearch;
import com.ticketing.shared.PageResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.format.annotation.DateTimeFormat;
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

    /** Upcoming events filtered by city, date range (UTC days, inclusive) and category, sorted by date or popularity. */
    @GetMapping("/search")
    PageResponse<EventListItem> search(
            @RequestParam(required = false) String city,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long category,
            @RequestParam(defaultValue = "date") String sort,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return queries.search(new EventSearch(city, from, to, category, EventSearch.Sort.parse(sort)), page, size);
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

package com.ticketing.event.api;

import com.ticketing.event.application.EventListItem;
import com.ticketing.event.application.EventQueryService;
import com.ticketing.event.application.VenueSummary;
import com.ticketing.shared.PageResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/venues")
class VenueController {

    private final EventQueryService queries;

    VenueController(EventQueryService queries) {
        this.queries = queries;
    }

    @GetMapping
    PageResponse<VenueSummary> list(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return queries.venues(page, size);
    }

    /** The venue's upcoming events, soonest first. */
    @GetMapping("/{venueId}/events")
    PageResponse<EventListItem> upcomingEvents(
            @PathVariable long venueId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return queries.upcomingAtVenue(venueId, page, size);
    }
}

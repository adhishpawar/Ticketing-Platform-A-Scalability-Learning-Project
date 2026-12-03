package com.ticketing.event.api;

import java.net.URI;

import com.ticketing.event.application.CategorySummary;
import com.ticketing.event.application.EventAdminService;
import com.ticketing.event.application.EventDetails;
import com.ticketing.event.application.PerformerSummary;
import com.ticketing.event.application.VenueSummary;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
class AdminEventController {

    record VenueRequest(@NotBlank @Size(max = 200) String name, @NotBlank @Size(max = 100) String city) {
    }

    record CategoryRequest(@NotBlank @Size(max = 100) String name) {
    }

    record PerformerRequest(@NotBlank @Size(max = 200) String name) {
    }

    private final EventAdminService admin;

    AdminEventController(EventAdminService admin) {
        this.admin = admin;
    }

    @PostMapping("/events")
    ResponseEntity<EventDetails> create(@Valid @RequestBody EventRequest request) {
        EventDetails created = admin.create(request.toDraft());
        return ResponseEntity.created(URI.create("/api/events/" + created.id())).body(created);
    }

    @PutMapping("/events/{eventId}")
    EventDetails update(@PathVariable long eventId, @Valid @RequestBody EventRequest request) {
        return admin.update(eventId, request.toDraft());
    }

    @PostMapping("/venues")
    ResponseEntity<VenueSummary> createVenue(@Valid @RequestBody VenueRequest request) {
        VenueSummary created = admin.createVenue(request.name().strip(), request.city().strip());
        return ResponseEntity.created(URI.create("/api/venues/" + created.id() + "/events")).body(created);
    }

    @PostMapping("/categories")
    ResponseEntity<CategorySummary> createCategory(@Valid @RequestBody CategoryRequest request) {
        return ResponseEntity.status(201).body(admin.createCategory(request.name().strip()));
    }

    @PostMapping("/performers")
    ResponseEntity<PerformerSummary> createPerformer(@Valid @RequestBody PerformerRequest request) {
        return ResponseEntity.status(201).body(admin.createPerformer(request.name().strip()));
    }
}

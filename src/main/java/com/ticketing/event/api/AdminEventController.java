package com.ticketing.event.api;

import java.net.URI;

import com.ticketing.event.application.EventAdminService;
import com.ticketing.event.application.EventDetails;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/events")
class AdminEventController {

    private final EventAdminService admin;

    AdminEventController(EventAdminService admin) {
        this.admin = admin;
    }

    @PostMapping
    ResponseEntity<EventDetails> create(@Valid @RequestBody EventRequest request) {
        EventDetails created = admin.create(request.toDraft());
        return ResponseEntity.created(URI.create("/api/events/" + created.id())).body(created);
    }

    @PutMapping("/{eventId}")
    EventDetails update(@PathVariable long eventId, @Valid @RequestBody EventRequest request) {
        return admin.update(eventId, request.toDraft());
    }
}

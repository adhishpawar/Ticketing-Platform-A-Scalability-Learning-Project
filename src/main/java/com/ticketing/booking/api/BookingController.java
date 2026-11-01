package com.ticketing.booking.api;

import java.net.URI;

import com.ticketing.booking.application.BookingDetails;
import com.ticketing.booking.application.BookingQueryService;
import com.ticketing.booking.application.BookingService;
import com.ticketing.booking.domain.CustomerContact;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class BookingController {

    /** Per-booking ticket limit is venue policy (assumption A4), not a database rule. */
    static final int MAX_TICKETS_PER_BOOKING = 10;

    record BookingRequest(
            @NotNull Long tierId,
            @NotBlank @Size(max = 200) String customerName,
            @NotBlank @Email @Size(max = 254) String customerEmail,
            @NotNull @Min(1) @Max(MAX_TICKETS_PER_BOOKING) Integer quantity) {
    }

    private final BookingService bookings;
    private final BookingQueryService queries;

    BookingController(BookingService bookings, BookingQueryService queries) {
        this.bookings = bookings;
        this.queries = queries;
    }

    /** Not idempotent: every accepted request creates a new booking (docs/02-stage-1-plan.md §6.3). */
    @PostMapping("/api/events/{eventId}/bookings")
    ResponseEntity<BookingDetails> book(@PathVariable long eventId, @Valid @RequestBody BookingRequest request) {
        BookingDetails booking = bookings.book(eventId, request.tierId(),
                new CustomerContact(request.customerName().strip(), request.customerEmail().strip()),
                request.quantity());
        return ResponseEntity.created(URI.create("/api/bookings/" + booking.reference())).body(booking);
    }

    @GetMapping("/api/bookings/{reference}")
    BookingDetails get(@PathVariable String reference) {
        return queries.get(reference);
    }
}

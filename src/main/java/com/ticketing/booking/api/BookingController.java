package com.ticketing.booking.api;

import java.net.URI;

import com.ticketing.booking.application.BookingDetails;
import com.ticketing.booking.application.BookingQueryService;
import com.ticketing.booking.application.BookingService;
import com.ticketing.booking.domain.CustomerContact;
import com.ticketing.customer.CustomerPrincipal;
import com.ticketing.shared.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class BookingController {

    /** Per-booking ticket limit is venue policy (assumption A4), not a database rule. */
    static final int MAX_TICKETS_PER_BOOKING = 10;

    /** Since Stage 3 the customer's name and email come from their account, not the request. */
    record BookingRequest(
            @NotNull Long tierId,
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
    ResponseEntity<BookingDetails> book(@PathVariable long eventId, @Valid @RequestBody BookingRequest request,
                                        @AuthenticationPrincipal CustomerPrincipal customer) {
        BookingDetails booking = bookings.book(eventId, request.tierId(), customer.id(),
                new CustomerContact(customer.name(), customer.email()), request.quantity());
        return ResponseEntity.created(URI.create("/api/bookings/" + booking.reference())).body(booking);
    }

    @GetMapping("/api/bookings/{reference}")
    BookingDetails get(@PathVariable String reference, @AuthenticationPrincipal CustomerPrincipal customer) {
        return queries.get(reference, customer.id());
    }

    /** The signed-in customer's bookings, newest first. */
    @GetMapping("/api/me/bookings")
    PageResponse<BookingDetails> myBookings(
            @AuthenticationPrincipal CustomerPrincipal customer,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return queries.history(customer.id(), page, size);
    }
}

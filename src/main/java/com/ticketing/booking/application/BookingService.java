package com.ticketing.booking.application;

import java.time.Clock;

import com.ticketing.booking.domain.Booking;
import com.ticketing.booking.domain.BookingReference;
import com.ticketing.booking.domain.CustomerContact;
import com.ticketing.booking.infrastructure.BookingRepository;
import com.ticketing.event.TicketInventory;
import com.ticketing.event.TicketReservation;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingService {

    private final TicketInventory inventory;
    private final BookingRepository bookings;
    private final Clock clock;

    BookingService(TicketInventory inventory, BookingRepository bookings, Clock clock) {
        this.inventory = inventory;
        this.bookings = bookings;
        this.clock = clock;
    }

    /**
     * Reserves tickets and records the booking in one transaction: lock tier row, check and
     * update capacity, insert booking, commit. Each call creates a new booking; there is no
     * deduplication of repeated submissions in Stage 1 (docs/02-stage-1-plan.md §6.3).
     */
    @Transactional
    public BookingDetails book(long eventId, long tierId, long customerId, CustomerContact contact, int quantity) {
        TicketReservation reservation = inventory.reserve(eventId, tierId, quantity);
        Booking booking = bookings.save(new Booking(BookingReference.generate(), eventId, tierId, customerId, contact, quantity,
                reservation.unitPrice(), clock.instant()));
        return BookingDetails.of(booking, reservation.event(), reservation.tier());
    }
}

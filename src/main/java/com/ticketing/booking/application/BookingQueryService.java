package com.ticketing.booking.application;

import com.ticketing.booking.domain.BookingReference;
import com.ticketing.booking.infrastructure.BookingRepository;
import com.ticketing.event.EventCatalog;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingQueryService {

    private final BookingRepository bookings;
    private final EventCatalog events;

    BookingQueryService(BookingRepository bookings, EventCatalog events) {
        this.bookings = bookings;
        this.events = events;
    }

    /**
     * One of the customer's own bookings. Malformed, unknown and other customers' references are all
     * reported the same way, so nothing is revealed about bookings that are not theirs.
     */
    @Transactional(readOnly = true)
    public BookingDetails get(String reference, long customerId) {
        if (!BookingReference.isWellFormed(reference)) {
            throw new BookingNotFoundException();
        }
        return bookings.findByReference(reference)
                .filter(booking -> booking.getCustomerId() == customerId)
                .map(booking -> BookingDetails.of(booking, events.summary(booking.getEventId()),
                        events.tier(booking.getPriceTierId())))
                .orElseThrow(BookingNotFoundException::new);
    }
}

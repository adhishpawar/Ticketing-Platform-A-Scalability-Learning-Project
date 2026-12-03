package com.ticketing.booking.application;

import java.util.List;
import java.util.Map;

import com.ticketing.booking.domain.Booking;
import com.ticketing.booking.domain.BookingReference;
import com.ticketing.booking.infrastructure.BookingRepository;
import com.ticketing.event.EventCatalog;
import com.ticketing.event.EventSummary;
import com.ticketing.event.TierSummary;
import com.ticketing.shared.PageResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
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

    /**
     * A customer's bookings, newest first. Event and tier names for the whole page are fetched in
     * one statement each, not once per booking (the Stage 2 lesson, issue #9).
     */
    @Transactional(readOnly = true)
    public PageResponse<BookingDetails> history(long customerId, int page, int size) {
        Page<Booking> bookingPage = bookings.findByCustomerIdOrderByCreatedAtDescIdDesc(customerId, PageRequest.of(page, size));
        List<Booking> content = bookingPage.getContent();
        Map<Long, EventSummary> eventSummaries = events.summaries(content.stream().map(Booking::getEventId).distinct().toList());
        Map<Long, TierSummary> tierSummaries = events.tiers(content.stream().map(Booking::getPriceTierId).distinct().toList());
        return PageResponse.of(bookingPage, booking -> BookingDetails.of(booking,
                eventSummaries.get(booking.getEventId()), tierSummaries.get(booking.getPriceTierId())));
    }
}

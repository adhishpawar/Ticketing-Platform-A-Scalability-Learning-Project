package com.ticketing.booking.application;

import java.time.Instant;

import com.ticketing.booking.domain.Booking;
import com.ticketing.event.EventSummary;
import com.ticketing.event.TierSummary;
import com.ticketing.shared.Money;

public record BookingDetails(
        String reference,
        EventSummary event,
        TierSummary tier,
        String customerName,
        String customerEmail,
        int quantity,
        Money unitPrice,
        Money totalPrice,
        Instant createdAt) {

    static BookingDetails of(Booking booking, EventSummary event, TierSummary tier) {
        return new BookingDetails(booking.getReference(), event, tier, booking.getContact().name(),
                booking.getContact().email(), booking.getQuantity(), booking.getUnitPrice(), booking.totalPrice(),
                booking.getCreatedAt());
    }
}

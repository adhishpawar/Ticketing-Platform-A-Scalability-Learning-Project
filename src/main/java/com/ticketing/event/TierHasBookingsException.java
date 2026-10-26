package com.ticketing.event;

import java.util.Map;

import com.ticketing.shared.ApiException;
import org.springframework.http.HttpStatus;

public class TierHasBookingsException extends ApiException {

    public TierHasBookingsException(long tierId, int ticketsBooked) {
        super(HttpStatus.CONFLICT, "TIER_HAS_BOOKINGS",
                "Price tier " + tierId + " has " + ticketsBooked + " tickets booked and cannot be removed",
                Map.of("ticketsBooked", ticketsBooked));
    }
}

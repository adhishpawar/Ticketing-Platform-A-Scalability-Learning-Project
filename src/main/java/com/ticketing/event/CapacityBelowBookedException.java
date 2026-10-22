package com.ticketing.event;

import java.util.Map;

import com.ticketing.shared.ApiException;
import org.springframework.http.HttpStatus;

public class CapacityBelowBookedException extends ApiException {

    public CapacityBelowBookedException(int requestedCapacity, int ticketsBooked) {
        super(HttpStatus.CONFLICT, "CAPACITY_BELOW_BOOKED",
                "Capacity " + requestedCapacity + " is below the " + ticketsBooked + " tickets already booked",
                Map.of("ticketsBooked", ticketsBooked));
    }
}

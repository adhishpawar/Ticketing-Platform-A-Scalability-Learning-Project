package com.ticketing.event;

import java.util.Map;

import com.ticketing.shared.ApiException;
import org.springframework.http.HttpStatus;

public class TicketsUnavailableException extends ApiException {

    public TicketsUnavailableException(int requested, int available) {
        super(HttpStatus.CONFLICT, "TICKETS_UNAVAILABLE",
                "Requested " + requested + " tickets but only " + available + " are available",
                Map.of("ticketsAvailable", available));
    }
}

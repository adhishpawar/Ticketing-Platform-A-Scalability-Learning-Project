package com.ticketing.event;

import com.ticketing.shared.ApiException;
import org.springframework.http.HttpStatus;

public class TierNotFoundException extends ApiException {

    public TierNotFoundException(long tierId) {
        super(HttpStatus.NOT_FOUND, "TIER_NOT_FOUND", "Price tier " + tierId + " does not exist for this event");
    }
}

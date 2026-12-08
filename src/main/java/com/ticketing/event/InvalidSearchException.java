package com.ticketing.event;

import com.ticketing.shared.ApiException;
import org.springframework.http.HttpStatus;

public class InvalidSearchException extends ApiException {

    public InvalidSearchException(String message) {
        super(HttpStatus.BAD_REQUEST, "INVALID_SEARCH", message);
    }
}

package com.ticketing.customer;

import com.ticketing.shared.ApiException;
import org.springframework.http.HttpStatus;

public class EmailAlreadyRegisteredException extends ApiException {

    public EmailAlreadyRegisteredException() {
        super(HttpStatus.CONFLICT, "EMAIL_TAKEN", "An account with this email already exists");
    }
}

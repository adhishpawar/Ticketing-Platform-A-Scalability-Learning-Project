package com.ticketing.booking.domain;

import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** Who to expect at the door. Stage 1 has no customer accounts, so this is all we keep. */
@Embeddable
public record CustomerContact(
        @Column(name = "customer_name", nullable = false, length = 200) String name,
        @Column(name = "customer_email", nullable = false, length = 254) String email) {

    public CustomerContact {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(email, "email");
    }
}

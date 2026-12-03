package com.ticketing.customer.infrastructure;

import java.util.Optional;

import com.ticketing.customer.domain.Customer;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerRepository extends JpaRepository<Customer, Long> {

    /** {@code email} must already be normalised ({@link Customer#normalise}). */
    Optional<Customer> findByEmail(String email);
}

package com.ticketing.customer.application;

import java.time.Clock;

import com.ticketing.customer.EmailAlreadyRegisteredException;
import com.ticketing.customer.domain.Customer;
import com.ticketing.customer.infrastructure.CustomerRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerService {

    public record CustomerSummary(long id, String name, String email) {
    }

    private final CustomerRepository customers;
    private final PasswordEncoder passwords;
    private final Clock clock;

    CustomerService(CustomerRepository customers, PasswordEncoder passwords, Clock clock) {
        this.customers = customers;
        this.passwords = passwords;
        this.clock = clock;
    }

    /**
     * Creates an account. An email already used for a booking before accounts existed is not
     * claimable: nothing proves the caller owns that address (there is no email verification yet).
     */
    @Transactional
    public CustomerSummary register(String name, String email, String rawPassword) {
        String normalised = Customer.normalise(email);
        if (customers.findByEmail(normalised).isPresent()) {
            throw new EmailAlreadyRegisteredException();
        }
        String hash = passwords.encode(rawPassword);
        try {
            Customer customer = customers.saveAndFlush(new Customer(normalised, name, hash, clock.instant()));
            return new CustomerSummary(customer.getId(), customer.getName(), customer.getEmail());
        } catch (DataIntegrityViolationException e) {
            throw new EmailAlreadyRegisteredException();   // two registrations raced for the same email
        }
    }
}

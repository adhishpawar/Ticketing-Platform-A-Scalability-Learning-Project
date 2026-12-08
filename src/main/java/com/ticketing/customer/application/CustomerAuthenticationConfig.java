package com.ticketing.customer.application;

import com.ticketing.customer.CustomerPrincipal;
import com.ticketing.customer.domain.Customer;
import com.ticketing.customer.infrastructure.CustomerRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Customers sign in with their email and password (HTTP Basic). This module contributes an
 * {@link AuthenticationProvider}; the shared security configuration combines it with the admin
 * one and decides which paths need which role.
 */
@Configuration(proxyBeanMethods = false)
class CustomerAuthenticationConfig {

    /** Tried first: customers are almost all of the authenticated traffic and pay for one password check. */
    @Bean
    @Order(1)
    AuthenticationProvider customerAuthentication(CustomerRepository customers, PasswordEncoder passwords) {
        UserDetailsService byEmail = email -> customers.findByEmail(Customer.normalise(email))
                .filter(Customer::canSignIn)
                .map(c -> new CustomerPrincipal(c.getId(), c.getName(), c.getEmail(), c.getPasswordHash()))
                .orElseThrow(() -> new UsernameNotFoundException("no customer account"));
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(byEmail);
        provider.setPasswordEncoder(passwords);
        return provider;
    }
}

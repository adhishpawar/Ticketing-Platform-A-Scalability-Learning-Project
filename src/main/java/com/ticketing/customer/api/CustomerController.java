package com.ticketing.customer.api;

import java.nio.charset.StandardCharsets;

import com.ticketing.customer.application.CustomerService;
import com.ticketing.customer.application.CustomerService.CustomerSummary;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class CustomerController {

    /** BCrypt reads at most 72 bytes; longer passwords would be silently truncated. */
    record RegistrationRequest(
            @NotBlank @Size(max = 200) String name,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 12, max = 72) String password) {

        /** BCrypt rejects more than 72 bytes, and a character can be up to 4 bytes in UTF-8. */
        @AssertTrue(message = "password must be at most 72 bytes in UTF-8")
        boolean isPasswordWithinBcryptLimit() {
            return password == null || password.getBytes(StandardCharsets.UTF_8).length <= 72;
        }
    }

    private final CustomerService customers;

    CustomerController(CustomerService customers) {
        this.customers = customers;
    }

    @PostMapping("/api/customers")
    ResponseEntity<CustomerSummary> register(@Valid @RequestBody RegistrationRequest request) {
        return ResponseEntity.status(201)
                .body(customers.register(request.name().strip(), request.email(), request.password()));
    }
}

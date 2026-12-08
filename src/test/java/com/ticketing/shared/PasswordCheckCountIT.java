package com.ticketing.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mockingDetails;

import java.util.Map;

import com.ticketing.support.ApiIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * BCrypt is deliberately slow, so the customer path (the one under load) must pay for it once.
 *
 * <p>Two authentication providers are tried in order (customer first, see {@code @Order} on the
 * beans). Spring hashes a dummy password when a provider does not know the user, to hide that
 * from timing, so the other cases cost two checks. Measured, accepted: admin requests are rare and
 * a wrong password costs an attacker's request twice, not a customer's.
 */
class PasswordCheckCountIT extends ApiIntegrationTest {

    @MockitoSpyBean
    PasswordEncoder passwordEncoder;

    long eventId;
    long tierId;

    @BeforeEach
    void seed() {
        deleteAllData();
        defaultCustomerId();
        eventId = createEvent("Gig", daysFromNow(3), 100);
        tierId = tierIdOf(eventId);
    }

    @Test
    void aCustomerRequestChecksThePasswordOnce() {
        long checks = checksFor(() -> customerGet(CUSTOMER_EMAIL, CUSTOMER_PASSWORD, "/api/bookings/ABCDEFGH01"));

        System.out.println("PASSWORD-CHECKS customer request = " + checks);
        assertThat(checks).as("password checks for one customer request").isEqualTo(1);
    }

    @Test
    void anAdminRequestChecksThePasswordTwice() {
        long checks = checksFor(() -> adminPost("/api/admin/categories", Map.of("name", "Checks")));

        System.out.println("PASSWORD-CHECKS admin request = " + checks);
        assertThat(checks).as("admin: the customer provider's dummy check plus the real one").isEqualTo(2);
    }

    @Test
    void aWrongCustomerPasswordIsCheckedTwice() {
        long checks = checksFor(() -> customerGet(CUSTOMER_EMAIL, "wrong-password-here", "/api/bookings/ABCDEFGH01"));

        System.out.println("PASSWORD-CHECKS wrong password = " + checks);
        assertThat(checks).as("rejected: the customer's check plus the admin provider's dummy check").isEqualTo(2);
    }

    private long checksFor(Runnable request) {
        request.run();                       // warm-up
        clearInvocations(passwordEncoder);
        request.run();
        return mockingDetails(passwordEncoder).getInvocations().stream()
                .filter(i -> i.getMethod().getName().equals("matches"))
                .count();
    }
}

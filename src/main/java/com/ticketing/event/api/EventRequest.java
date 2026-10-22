package com.ticketing.event.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.Set;
import java.util.stream.Collectors;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.ticketing.event.application.EventAdminService.EventDraft;
import com.ticketing.shared.Money;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Admin create/replace payload. */
record EventRequest(
        @NotBlank @Size(max = 200) String name,
        @Size(max = 2000) String description,
        @NotNull @Future Instant startsAt,
        @NotNull @Min(1) @Max(100_000) Integer capacity,
        @NotNull @Valid PriceRequest ticketPrice) {

    record PriceRequest(
            @NotNull @DecimalMin("0.00") @DecimalMax("100000.00") @Digits(integer = 6, fraction = 2) BigDecimal amount,
            @NotNull String currency) {

        private static final Set<String> ISO_CURRENCIES = Currency.getAvailableCurrencies().stream()
                .map(Currency::getCurrencyCode)
                .collect(Collectors.toUnmodifiableSet());

        @JsonIgnore
        @AssertTrue(message = "must be an ISO 4217 currency code")
        public boolean isCurrencyValid() {
            return currency == null || ISO_CURRENCIES.contains(currency);
        }
    }

    EventDraft toDraft() {
        return new EventDraft(name.strip(), description, startsAt, capacity,
                new Money(ticketPrice.amount(), ticketPrice.currency()));
    }
}

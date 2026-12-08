package com.ticketing.event.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.ticketing.event.application.EventAdminService.EventDraft;
import com.ticketing.event.domain.Event;
import com.ticketing.event.domain.TierSpec;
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
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Admin create/replace payload. On replace, a tier with an {@code id} is updated, a tier without
 * one is added, and an omitted tier is removed (only if nothing was sold from it).
 */
record EventRequest(
        @NotBlank @Size(max = 200) String name,
        @Size(max = 2000) String description,
        @NotNull @Future Instant startsAt,
        @NotNull Long venueId,
        @NotNull Long categoryId,
        @NotEmpty @Size(max = Event.MAX_PERFORMERS) List<@NotNull Long> performerIds,
        @NotEmpty @Size(max = Event.MAX_TIERS) List<@NotNull @Valid TierRequest> tiers) {

    record TierRequest(
            Long id,
            @NotBlank @Size(max = 100) String name,
            @NotNull @Valid PriceRequest price,
            @NotNull @Min(1) @Max(100_000) Integer capacity) {
    }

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

    @JsonIgnore
    @AssertTrue(message = "a performer can appear only once")
    public boolean isPerformersDistinct() {
        return performerIds == null || new HashSet<>(performerIds).size() == performerIds.size();
    }

    @JsonIgnore
    @AssertTrue(message = "all tiers of an event must use one currency")
    public boolean isSingleCurrency() {
        return tiers == null || tiers.stream()
                .filter(t -> t != null && t.price() != null && t.price().currency() != null)
                .map(t -> t.price().currency()).distinct().count() <= 1;
    }

    EventDraft toDraft() {
        List<TierSpec> specs = tiers.stream()
                .map(t -> new TierSpec(t.id(), t.name().strip(), new Money(t.price().amount(), t.price().currency()),
                        t.capacity()))
                .toList();
        return new EventDraft(name.strip(), description, startsAt, venueId, categoryId, performerIds, specs);
    }
}

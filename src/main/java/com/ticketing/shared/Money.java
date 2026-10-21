package com.ticketing.shared;

import java.math.BigDecimal;
import java.util.Currency;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A non-negative amount in an ISO 4217 currency. Owning entities choose the column names
 * with {@code @AttributeOverride}.
 */
@Embeddable
public record Money(
        @Column(precision = 10, scale = 2) BigDecimal amount,
        @JdbcTypeCode(SqlTypes.CHAR) @Column(length = 3) String currency) {

    public Money {
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(currency, "currency");
        if (amount.signum() < 0) {
            throw new IllegalArgumentException("amount must not be negative");
        }
        if (amount.scale() > 2) {
            throw new IllegalArgumentException("amount must have at most 2 decimal places");
        }
        Currency.getInstance(currency); // rejects codes that are not ISO 4217
        amount = amount.setScale(2);
    }

    public static Money of(String amount, String currency) {
        return new Money(new BigDecimal(amount), currency);
    }

    public Money times(int quantity) {
        return new Money(amount.multiply(BigDecimal.valueOf(quantity)), currency);
    }
}

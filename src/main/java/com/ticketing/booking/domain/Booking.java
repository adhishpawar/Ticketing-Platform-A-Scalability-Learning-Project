package com.ticketing.booking.domain;

import java.time.Instant;
import java.util.Objects;

import com.ticketing.shared.Money;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Tickets booked for one event, payable at the door. Holds the event's id only: the Event entity
 * belongs to the event module.
 */
@Entity
@Table(name = "booking")
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 10, unique = true)
    private String reference;

    @Column(name = "event_id", nullable = false)
    private long eventId;

    @Embedded
    private CustomerContact contact;

    @Column(nullable = false)
    private int quantity;

    @Embedded
    @AttributeOverride(name = "amount", column = @Column(name = "unit_price_amount", nullable = false, precision = 10, scale = 2))
    @AttributeOverride(name = "currency", column = @Column(name = "unit_price_currency", nullable = false, length = 3))
    private Money unitPrice;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Booking() {
        // for JPA
    }

    public Booking(String reference, long eventId, CustomerContact contact, int quantity, Money unitPrice, Instant now) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive");
        }
        this.reference = Objects.requireNonNull(reference, "reference");
        this.eventId = eventId;
        this.contact = Objects.requireNonNull(contact, "contact");
        this.quantity = quantity;
        this.unitPrice = Objects.requireNonNull(unitPrice, "unitPrice");
        this.createdAt = now;
    }

    /** The amount due at the door. */
    public Money totalPrice() {
        return unitPrice.times(quantity);
    }

    public Long getId() { return id; }
    public String getReference() { return reference; }
    public long getEventId() { return eventId; }
    public CustomerContact getContact() { return contact; }
    public int getQuantity() { return quantity; }
    public Money getUnitPrice() { return unitPrice; }
    public Instant getCreatedAt() { return createdAt; }
}

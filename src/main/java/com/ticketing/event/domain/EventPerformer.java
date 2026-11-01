package com.ticketing.event.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;

/** A performer's place on an event's bill; the lowest billing order is the headliner. */
@Entity
@Table(name = "event_performer")
public class EventPerformer {

    @EmbeddedId
    private EventPerformerId id = new EventPerformerId();

    @MapsId("eventId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id")
    private Event event;

    @MapsId("performerId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "performer_id")
    private Performer performer;

    @Column(name = "billing_order", nullable = false)
    private int billingOrder;

    protected EventPerformer() {
        // for JPA
    }

    EventPerformer(Event event, Performer performer, int billingOrder) {
        this.event = event;
        this.performer = performer;
        this.billingOrder = billingOrder;
    }

    void reorder(int billingOrder) {
        this.billingOrder = billingOrder;
    }

    public Event getEvent() { return event; }
    public Performer getPerformer() { return performer; }
    public int getBillingOrder() { return billingOrder; }
}

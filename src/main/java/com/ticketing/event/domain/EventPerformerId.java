package com.ticketing.event.domain;

import java.io.Serializable;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class EventPerformerId implements Serializable {

    @Column(name = "event_id")
    private Long eventId;

    @Column(name = "performer_id")
    private Long performerId;

    protected EventPerformerId() {
        // for JPA
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof EventPerformerId other
                && Objects.equals(eventId, other.eventId) && Objects.equals(performerId, other.performerId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(eventId, performerId);
    }
}

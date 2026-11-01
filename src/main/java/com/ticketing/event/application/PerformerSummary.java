package com.ticketing.event.application;

import com.ticketing.event.domain.Performer;

public record PerformerSummary(long id, String name) {

    static PerformerSummary of(Performer performer) {
        return new PerformerSummary(performer.getId(), performer.getName());
    }
}

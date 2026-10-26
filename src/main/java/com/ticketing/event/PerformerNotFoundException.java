package com.ticketing.event;

import java.util.List;
import java.util.Map;

import com.ticketing.shared.ApiException;
import org.springframework.http.HttpStatus;

public class PerformerNotFoundException extends ApiException {

    public PerformerNotFoundException(List<Long> performerIds) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "PERFORMER_NOT_FOUND",
                "Unknown performers: " + performerIds, Map.of("performerIds", performerIds));
    }
}

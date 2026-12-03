package com.ticketing.event.application;

import com.ticketing.event.domain.Category;

public record CategorySummary(long id, String name) {

    static CategorySummary of(Category category) {
        return new CategorySummary(category.getId(), category.getName());
    }
}

package com.ticketing.event.application;

import java.time.LocalDate;
import java.util.Locale;

import com.ticketing.event.InvalidSearchException;

/**
 * Search filters for upcoming events. Every filter is optional. Dates are calendar days in UTC,
 * both inclusive.
 */
public record EventSearch(String city, LocalDate from, LocalDate to, Long categoryId, Sort sort) {

    public enum Sort {
        /** Soonest first. */
        DATE,
        /** Most tickets sold in the last 30 days first (docs/06-stage-3-plan.md, S3-D3). */
        POPULARITY;

        public static Sort parse(String value) {
            try {
                return valueOf(value.strip().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new InvalidSearchException("sort must be 'date' or 'popularity'");
            }
        }
    }

    public EventSearch {
        if (from != null && to != null && from.isAfter(to)) {
            throw new InvalidSearchException("'from' must not be after 'to'");
        }
        city = city == null || city.isBlank() ? null : city.strip();
        sort = sort == null ? Sort.DATE : sort;
    }
}

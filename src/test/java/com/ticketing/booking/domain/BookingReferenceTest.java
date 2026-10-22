package com.ticketing.booking.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

class BookingReferenceTest {

    @Test
    void generatesWellFormedReferencesFromTheCrockfordAlphabet() {
        for (int i = 0; i < 1_000; i++) {
            String reference = BookingReference.generate();
            assertThat(reference).hasSize(10).matches("[0-9A-HJKMNP-TV-Z]{10}");
            assertThat(BookingReference.isWellFormed(reference)).isTrue();
        }
    }

    @Test
    void generatedReferencesAreNotRepeatedInPractice() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 100_000; i++) {
            seen.add(BookingReference.generate());
        }
        assertThat(seen).hasSize(100_000);
    }

    @Test
    void rejectsMalformedReferences() {
        assertThat(BookingReference.isWellFormed(null)).isFalse();
        assertThat(BookingReference.isWellFormed("ABC")).isFalse();
        assertThat(BookingReference.isWellFormed("abcdefghjk")).isFalse();
        assertThat(BookingReference.isWellFormed("ABCDEFGHIL")).isFalse(); // I and L are excluded
        assertThat(BookingReference.isWellFormed("0123456789A")).isFalse();
    }
}

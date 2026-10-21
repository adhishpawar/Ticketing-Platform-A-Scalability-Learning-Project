package com.ticketing.booking.domain;

import java.security.SecureRandom;
import java.util.regex.Pattern;

/**
 * The customer-facing booking key: 10 characters of Crockford base-32 (~50 bits) from a
 * cryptographically strong source. It exposes the booking's contact details, so it must not be
 * guessable or sequential.
 */
public final class BookingReference {

    static final String ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";
    static final int LENGTH = 10;
    private static final Pattern FORMAT = Pattern.compile("[0-9A-HJKMNP-TV-Z]{" + LENGTH + "}");
    private static final SecureRandom RANDOM = new SecureRandom();

    private BookingReference() {
    }

    public static String generate() {
        char[] chars = new char[LENGTH];
        for (int i = 0; i < LENGTH; i++) {
            chars[i] = ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length()));
        }
        return new String(chars);
    }

    public static boolean isWellFormed(String candidate) {
        return candidate != null && FORMAT.matcher(candidate).matches();
    }
}

package com.sumitdev.login.auth.validation;

import com.sumitdev.login.auth.exception.InvalidRegionCodeException;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Set;

/** Normalizes and validates ISO 3166-1 alpha-2 country codes. */
@Component
public class RegionCodePolicy {
    private static final Set<String> ISO_COUNTRY_CODES = Set.of(Locale.getISOCountries());

    /**
     * Checks whether a value is already a valid canonical country code.
     *
     * @param value country code to check
     * @return true when the value is a real uppercase alpha-2 code
     */
    public boolean isValid(String value) {
        return value != null && value.matches("[A-Z]{2}") && ISO_COUNTRY_CODES.contains(value);
    }

    /**
     * Trims, uppercases, and validates a submitted country code.
     *
     * @param value submitted country code
     * @return normalized ISO 3166-1 alpha-2 country code
     * @throws InvalidRegionCodeException when the value is missing or invalid
     */
    public String normalizeAndValidate(String value) {
        String normalized = value == null ? null : value.trim().toUpperCase(Locale.ROOT);
        if (!isValid(normalized)) {
            throw new InvalidRegionCodeException();
        }
        return normalized;
    }
}

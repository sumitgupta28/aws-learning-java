package com.sumitdev.login.auth.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/** Jakarta Validation adapter for country-code policy. */
public class IsoCountryCodeValidator implements ConstraintValidator<IsoCountryCode, String> {
    private final RegionCodePolicy regionCodePolicy;

    /** Creates a validator for Jakarta Validation's non-Spring bootstrap path. */
    public IsoCountryCodeValidator() {
        this(new RegionCodePolicy());
    }

    /**
     * Creates the validator.
     *
     * @param regionCodePolicy country-code policy
     */
    public IsoCountryCodeValidator(RegionCodePolicy regionCodePolicy) {
        this.regionCodePolicy = regionCodePolicy;
    }

    /** {@inheritDoc} */
    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        return value == null || regionCodePolicy.isValid(value);
    }
}

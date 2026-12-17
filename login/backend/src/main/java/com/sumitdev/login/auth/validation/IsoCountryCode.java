package com.sumitdev.login.auth.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Validates an ISO 3166-1 alpha-2 country code. */
@Documented
@Constraint(validatedBy = IsoCountryCodeValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface IsoCountryCode {
    /** Returns the validation failure message. */
    String message() default "must be a valid ISO 3166-1 alpha-2 country code";

    /** Returns validation groups. */
    Class<?>[] groups() default {};

    /** Returns validation payload. */
    Class<? extends Payload>[] payload() default {};
}

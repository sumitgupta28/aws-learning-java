package com.sumitdev.login.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Enumeration-safe registration response. */
@Schema(description = "Registration acknowledgement")
public record RegistrationResponse(String message) {

    /** Acknowledgement factory shared by all registration outcomes. */
    public static final String ACKNOWLEDGEMENT = "If the email is eligible, your account has been registered.";

    /**
     * Creates the uniform registration response.
     *
     * @return registration acknowledgement
     */
    public static RegistrationResponse acknowledged() {
        return new RegistrationResponse(ACKNOWLEDGEMENT);
    }
}

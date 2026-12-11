package com.example.quickbite.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/**
 * Request for a one-time code.
 *
 * @param email the email to send the code to
 */
@Schema(description = "Send-code request")
public record SendCodeRequest(@Schema(example = "alice@example.com") @NotBlank @Email String email) {
}

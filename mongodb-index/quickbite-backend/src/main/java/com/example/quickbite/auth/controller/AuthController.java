package com.example.quickbite.auth.controller;

import com.example.quickbite.auth.dto.SendCodeRequest;
import com.example.quickbite.auth.dto.SendCodeResponse;
import com.example.quickbite.auth.dto.VerifyCodeRequest;
import com.example.quickbite.auth.dto.VerifyCodeResponse;
import com.example.quickbite.auth.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** One-time-code authentication endpoints. */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService service;

    /**
     * Generates a one-time code.
     *
     * @param request the email
     * @return the code and expiry
     */
    @Operation(summary = "Send a one-time code", description = "Code expires after 5 minutes (TTL index)")
    @ApiResponse(responseCode = "200", description = "Code generated")
    @PostMapping("/send-code")
    public SendCodeResponse sendCode(@Valid @RequestBody final SendCodeRequest request) {
        return service.sendCode(request.email());
    }

    /**
     * Verifies a one-time code.
     *
     * @param request email and code
     * @return the verification result
     */
    @Operation(summary = "Verify a one-time code")
    @ApiResponse(responseCode = "200", description = "Code verified")
    @ApiResponse(responseCode = "401", description = "Invalid or expired code")
    @PostMapping("/verify-code")
    public VerifyCodeResponse verifyCode(@Valid @RequestBody final VerifyCodeRequest request) {
        return service.verifyCode(request.email(), request.code());
    }
}

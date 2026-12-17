package com.sumitdev.login.auth.controller;

import com.sumitdev.login.auth.dto.AccessTokenResponse;
import com.sumitdev.login.auth.dto.LoginRequest;
import com.sumitdev.login.auth.dto.RegisterRequest;
import com.sumitdev.login.auth.dto.RegistrationResponse;
import com.sumitdev.login.auth.service.AuthService;
import com.sumitdev.login.auth.service.AuthenticationTokens;
import com.sumitdev.login.auth.service.JwtService;
import com.sumitdev.login.auth.util.RefreshTokenCookieFactory;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** REST endpoints for registration and the token lifecycle. */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService authService;
    private final JwtService jwtService;
    private final RefreshTokenCookieFactory cookieFactory;

    /**
     * Creates the authentication controller.
     *
     * @param authService authentication operations
     * @param jwtService JWT metadata service
     * @param cookieFactory refresh-cookie builder
     */
    public AuthController(AuthService authService, JwtService jwtService, RefreshTokenCookieFactory cookieFactory) {
        this.authService = authService;
        this.jwtService = jwtService;
        this.cookieFactory = cookieFactory;
    }

    /**
     * Registers a user without exposing whether the email already exists.
     *
     * @param request validated registration credentials
     * @return uniform registration acknowledgement
     */
    @Operation(summary = "Register a user")
    @ApiResponse(responseCode = "201", description = "Registration request accepted")
    @PostMapping("/register")
    public ResponseEntity<RegistrationResponse> register(@Valid @RequestBody RegisterRequest request) {
        authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(RegistrationResponse.acknowledged());
    }

    /**
     * Authenticates a user and establishes a refresh-token family.
     *
     * @param request validated login credentials
     * @return access token and secure refresh cookie
     */
    @Operation(summary = "Authenticate a user")
    @ApiResponse(responseCode = "200", description = "Authentication successful")
    @ApiResponse(responseCode = "401", description = "Invalid credentials")
    @PostMapping("/login")
    public ResponseEntity<AccessTokenResponse> login(@Valid @RequestBody LoginRequest request) {
        return tokenResponse(authService.login(request));
    }

    /**
     * Rotates a valid refresh token and revokes its prior value.
     *
     * @param refreshToken opaque token supplied as a cookie
     * @param regionCode client-selected ISO country code
     * @return replacement access token and secure refresh cookie
     */
    @Operation(summary = "Rotate the refresh token")
    @ApiResponse(responseCode = "200", description = "Tokens refreshed")
    @ApiResponse(responseCode = "401", description = "Refresh token invalid, expired, or reused")
    @PostMapping("/refresh")
    public ResponseEntity<AccessTokenResponse> refresh(
            @CookieValue(name = "${app.auth.refresh-cookie-name}", required = false) String refreshToken,
            @RequestHeader(name = "X-Region-Code") String regionCode) {
        return tokenResponse(authService.refresh(refreshToken, regionCode));
    }

    /**
     * Revokes the refresh-token family and clears the browser cookie.
     *
     * @param refreshToken opaque token supplied as a cookie
     * @return empty response with an expired cookie
     */
    @Operation(summary = "Log out and revoke the token family")
    @ApiResponse(responseCode = "204", description = "Logout completed")
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @CookieValue(name = "${app.auth.refresh-cookie-name}", required = false) String refreshToken) {
        authService.logout(refreshToken);
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookieFactory.clear().toString()).build();
    }

    private ResponseEntity<AccessTokenResponse> tokenResponse(AuthenticationTokens tokens) {
        ResponseCookie cookie = cookieFactory.create(tokens.refreshToken());
        AccessTokenResponse body = new AccessTokenResponse(
                tokens.accessToken(), "Bearer", jwtService.accessTokenTtlSeconds());
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, cookie.toString()).body(body);
    }
}

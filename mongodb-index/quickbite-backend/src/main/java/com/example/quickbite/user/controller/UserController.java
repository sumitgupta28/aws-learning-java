package com.example.quickbite.user.controller;

import com.example.quickbite.user.dto.LoginRequest;
import com.example.quickbite.user.dto.RegisterRequest;
import com.example.quickbite.user.dto.UserResponse;
import com.example.quickbite.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** User registration and login endpoints. */
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService service;

    /**
     * Registers a user.
     *
     * @param request registration payload
     * @return the created user
     */
    @Operation(summary = "Register a user")
    @ApiResponse(responseCode = "201", description = "User created")
    @ApiResponse(responseCode = "409", description = "Email already registered")
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(@Valid @RequestBody final RegisterRequest request) {
        return service.register(request.email(), request.name());
    }

    /**
     * Logs a user in by email.
     *
     * @param request login payload
     * @return the matching user
     */
    @Operation(summary = "Login by email")
    @ApiResponse(responseCode = "200", description = "User found")
    @ApiResponse(responseCode = "404", description = "Unknown email")
    @PostMapping("/login")
    public UserResponse login(@Valid @RequestBody final LoginRequest request) {
        return service.login(request.email());
    }
}

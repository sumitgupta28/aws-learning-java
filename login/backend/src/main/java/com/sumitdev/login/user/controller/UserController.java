package com.sumitdev.login.user.controller;

import com.sumitdev.login.user.dto.UserProfileResponse;
import com.sumitdev.login.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Protected endpoints for the current authenticated user. */
@RestController
@RequestMapping("/api/v1/users")
public class UserController {
    private final UserService userService;

    /**
     * Creates the user controller.
     *
     * @param userService profile service
     */
    public UserController(UserService userService) {
        this.userService = userService;
    }

    /**
     * Returns the profile associated with the access-token subject.
     *
     * @param userId authenticated token subject
     * @return current user's public profile
     */
    @Operation(summary = "Get the current user")
    @ApiResponse(responseCode = "200", description = "Profile returned")
    @ApiResponse(responseCode = "401", description = "Access token missing or invalid")
    @GetMapping("/me")
    public UserProfileResponse me(@AuthenticationPrincipal UUID userId) {
        return userService.findProfile(userId);
    }
}

package com.example.sharding.user.controller;

import com.example.sharding.user.domain.UserProfile;
import com.example.sharding.user.dto.UserProfileRequest;
import com.example.sharding.user.dto.UserProfileResponse;
import com.example.sharding.user.service.UserProfileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** User profile API endpoints. */
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserProfileService service;

    /**
     * Creates or updates a profile.
     *
     * @param request profile details
     * @return saved profile and routing metadata
     */
    @Operation(summary = "Create or update a profile")
    @ApiResponse(responseCode = "200", description = "Profile saved")
    @ApiResponse(responseCode = "400", description = "Invalid profile")
    @PostMapping
    public UserProfileResponse save(@Valid @RequestBody final UserProfileRequest request) {
        return service.save(new UserProfile(request.userId(), request.username(), request.email()));
    }

    /**
     * Looks up a profile.
     *
     * @param userId profile key
     * @return profile and routing metadata
     */
    @Operation(summary = "Find a profile by user ID")
    @ApiResponse(responseCode = "200", description = "Profile found")
    @ApiResponse(responseCode = "404", description = "Profile not found")
    @GetMapping("/{userId}")
    public UserProfileResponse findById(@PathVariable final String userId) {
        return service.findById(userId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Profile not found: " + userId));
    }

    /**
     * Seeds deterministic profiles for migration demonstrations.
     *
     * @param count number of users
     * @return count processed
     */
    @Operation(summary = "Seed demo profiles")
    @ApiResponse(responseCode = "200", description = "Profiles seeded")
    @ApiResponse(responseCode = "400", description = "Count out of range")
    @PostMapping("/seed")
    public Map<String, Integer> seed(@RequestParam(defaultValue = "1000") final int count) {
        return Map.of("processed", service.seedUsers(count));
    }
}

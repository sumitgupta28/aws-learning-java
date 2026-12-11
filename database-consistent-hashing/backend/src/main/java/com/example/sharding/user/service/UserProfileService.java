package com.example.sharding.user.service;

import com.example.sharding.user.domain.UserProfile;
import com.example.sharding.user.dto.UserProfileResponse;
import com.example.sharding.user.repository.UserProfileRepository;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** Business operations for user profiles. Writes across shards are intentionally not represented as one transaction. */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserProfileService {

    private final UserProfileRepository repository;

    /**
     * Saves or updates a profile on its currently assigned shard.
     *
     * @param profile profile to save
     * @return saved profile with routing metadata
     */
    public UserProfileResponse save(final UserProfile profile) {
        final UserProfileResponse response = repository.save(profile);
        log.info("Saved profile {} on {}", profile.userId(), response.servedByShard());
        return response;
    }

    /**
     * Looks up a profile on its assigned primary shard.
     *
     * @param userId profile key
     * @return profile metadata, if the user exists
     */
    public Optional<UserProfileResponse> findById(final String userId) {
        if (userId == null || userId.isBlank()) {
            throw new IllegalArgumentException("userId must not be blank");
        }
        return repository.findById(userId);
    }

    /**
     * Creates or updates a deterministic range of demo users.
     *
     * @param count number of profiles to process
     * @return number processed
     */
    public int seedUsers(final int count) {
        final int processed = repository.seedUsers(count);
        log.info("Seeded {} user profiles", processed);
        return processed;
    }
}

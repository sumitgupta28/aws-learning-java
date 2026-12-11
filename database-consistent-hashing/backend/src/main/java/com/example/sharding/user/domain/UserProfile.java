package com.example.sharding.user.domain;

/** A user profile stored on a PostgreSQL shard. */
public record UserProfile(String userId, String username, String email) {
}

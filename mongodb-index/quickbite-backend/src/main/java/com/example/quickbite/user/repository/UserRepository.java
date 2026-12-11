package com.example.quickbite.user.repository;

import com.example.quickbite.user.domain.User;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

/** Repository for {@link User}; email lookups use the unique index. */
@Repository
public interface UserRepository extends MongoRepository<User, String> {

    /**
     * Finds a user by email.
     *
     * @param email the email
     * @return the user, if present
     */
    Optional<User> findByEmail(String email);
}

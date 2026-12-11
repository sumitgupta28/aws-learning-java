package com.example.quickbite.auth.repository;

import com.example.quickbite.auth.domain.LoginCode;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

/** Repository for {@link LoginCode}. */
@Repository
public interface LoginCodeRepository extends MongoRepository<LoginCode, String> {

    /**
     * Finds the newest code issued for an email with the given value.
     *
     * @param email the email
     * @param code  the code
     * @return the code document, if present
     */
    Optional<LoginCode> findFirstByEmailAndCodeOrderByCreatedAtDesc(String email, String code);

    /**
     * Deletes every code issued for an email.
     *
     * @param email the email
     */
    void deleteByEmail(String email);
}

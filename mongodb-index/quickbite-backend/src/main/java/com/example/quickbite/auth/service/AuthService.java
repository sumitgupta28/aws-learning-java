package com.example.quickbite.auth.service;

import com.example.quickbite.auth.domain.LoginCode;
import com.example.quickbite.auth.dto.SendCodeResponse;
import com.example.quickbite.auth.dto.VerifyCodeResponse;
import com.example.quickbite.auth.repository.LoginCodeRepository;
import com.example.quickbite.config.AppProperties;
import com.example.quickbite.exception.InvalidCodeException;
import com.example.quickbite.user.dto.UserResponse;
import com.example.quickbite.user.repository.UserRepository;
import com.example.quickbite.util.OtpGenerator;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** Issues and verifies one-time login codes. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final LoginCodeRepository repository;
    private final UserRepository userRepository;
    private final OtpGenerator otpGenerator;
    private final AppProperties properties;
    private final Clock clock;

    /**
     * Generates a six-digit code for an email, replacing any earlier code.
     *
     * @param email the email
     * @return the code and its expiry
     */
    public SendCodeResponse sendCode(final String email) {
        final String normalized = email.trim().toLowerCase();
        repository.deleteByEmail(normalized);
        final Instant now = Instant.now(clock);
        final LoginCode saved = repository.save(LoginCode.builder()
                .email(normalized).code(otpGenerator.sixDigits()).createdAt(now).build());
        final long ttl = properties.auth().codeTtlSeconds();
        log.info("Issued login code for {} (valid {}s)", normalized, ttl);
        return new SendCodeResponse(normalized, saved.getCode(), now, now.plusSeconds(ttl), ttl);
    }

    /**
     * Verifies a code. Expiry is also checked here because the TTL monitor only runs about once a minute.
     * A verified code is consumed.
     *
     * @param email the email
     * @param code  the code
     * @return the verification result
     * @throws InvalidCodeException when the code is wrong or expired
     */
    public VerifyCodeResponse verifyCode(final String email, final String code) {
        final String normalized = email.trim().toLowerCase();
        final LoginCode stored = repository.findFirstByEmailAndCodeOrderByCreatedAtDesc(normalized, code)
                .orElseThrow(() -> new InvalidCodeException("Invalid or expired code"));
        final Duration age = Duration.between(stored.getCreatedAt(), Instant.now(clock));
        if (age.getSeconds() >= properties.auth().codeTtlSeconds()) {
            repository.delete(stored);
            throw new InvalidCodeException("Invalid or expired code");
        }
        repository.delete(stored);
        log.info("Login code verified for {}", normalized);
        final UserResponse user = userRepository.findByEmail(normalized)
                .map(u -> new UserResponse(u.getId(), u.getEmail(), u.getName(), u.getCreatedAt()))
                .orElse(null);
        return new VerifyCodeResponse(true, "Code verified", user);
    }
}

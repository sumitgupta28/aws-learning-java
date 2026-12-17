package com.sumitdev.login.auth.service;

import com.sumitdev.login.auth.config.AuthProperties;
import com.sumitdev.login.auth.domain.RefreshToken;
import com.sumitdev.login.auth.dto.LoginRequest;
import com.sumitdev.login.auth.dto.RegisterRequest;
import com.sumitdev.login.auth.exception.InvalidCredentialsException;
import com.sumitdev.login.auth.exception.RefreshTokenException;
import com.sumitdev.login.auth.repository.RefreshTokenRepository;
import com.sumitdev.login.auth.validation.RegionCodePolicy;
import com.sumitdev.login.common.cache.LoginAttemptCounter;
import com.sumitdev.login.common.cache.SecurityStateCache;
import com.sumitdev.login.common.cache.UserSecurityState;
import com.sumitdev.login.common.util.TokenHasher;
import com.sumitdev.login.common.util.UuidV7Generator;
import com.sumitdev.login.user.domain.User;
import com.sumitdev.login.user.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/** Coordinates registration, login, refresh-token rotation, and logout. */
@Slf4j
@Service
@Transactional(readOnly = true)
public class AuthService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int REFRESH_TOKEN_BYTES = 32;

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final TokenHasher tokenHasher;
    private final UuidV7Generator uuidGenerator;
    private final SecurityStateCache securityStateCache;
    private final LoginAttemptCounter loginAttemptCounter;
    private final AuthProperties properties;
    private final RegionCodePolicy regionCodePolicy;
    private final Clock clock;
    private final String dummyPasswordHash;

    /**
     * Creates the authentication service and prepares its dummy password hash.
     *
     * @param userRepository user persistence
     * @param refreshTokenRepository refresh-token persistence
     * @param passwordEncoder Argon2 encoder
     * @param jwtService access-token service
     * @param tokenHasher opaque-token hasher
     * @param uuidGenerator UUIDv7 generator
     * @param securityStateCache failure-tolerant user security cache
     * @param loginAttemptCounter sliding-window attempt counter
     * @param properties authentication settings
     * @param regionCodePolicy country-code normalization and validation
     * @param clock application clock
     */
    public AuthService(UserRepository userRepository, RefreshTokenRepository refreshTokenRepository,
                       PasswordEncoder passwordEncoder, JwtService jwtService, TokenHasher tokenHasher,
                       UuidV7Generator uuidGenerator, SecurityStateCache securityStateCache,
                       LoginAttemptCounter loginAttemptCounter, AuthProperties properties,
                       RegionCodePolicy regionCodePolicy, Clock clock) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.tokenHasher = tokenHasher;
        this.uuidGenerator = uuidGenerator;
        this.securityStateCache = securityStateCache;
        this.loginAttemptCounter = loginAttemptCounter;
        this.properties = properties;
        this.regionCodePolicy = regionCodePolicy;
        this.clock = clock;
        this.dummyPasswordHash = passwordEncoder.encode(randomRefreshToken());
    }

    /**
     * Registers a user while returning the same externally observable result for duplicate email addresses.
     * Password hashing is performed before the existence check to reduce account-enumeration timing differences.
     *
     * @param request validated registration request
     */
    @Transactional
    public void register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        String passwordHash = passwordEncoder.encode(request.password());
        String regionCode = regionCodePolicy.normalizeAndValidate(request.regionCode());
        if (userRepository.existsByEmail(email)) {
            log.info("Registration request matched an existing email hash");
            return;
        }
        Instant now = clock.instant();
        User user = User.create(uuidGenerator.generate(), email, passwordHash, regionCode, now);
        userRepository.save(user);
        cacheUserAfterCommit(user);
        log.info("Registered user {} in region {}", "[id generated]", regionCode);
    }

    /**
     * Authenticates credentials and creates a new refresh-token family.
     *
     * @param request validated login request
     * @return access and opaque refresh tokens
     */
    @Transactional
    public AuthenticationTokens login(LoginRequest request) {
        String email = normalizeEmail(request.email());
        recordLoginAttempt(email);
        Optional<UserSecurityState> securityState = findCachedUser(email);
        if (securityState.isEmpty()) {
            securityState = userRepository.findByEmail(email).map(user -> {
                cacheUser(user);
                return toSecurityState(user);
            });
        }
        String encodedPassword = securityState.map(UserSecurityState::passwordHash).orElse(dummyPasswordHash);
        boolean matches = passwordEncoder.matches(request.password(), encodedPassword);
        String regionCode = regionCodePolicy.normalizeAndValidate(request.regionCode());
        if (!matches || securityState.isEmpty()) {
            throw new InvalidCredentialsException();
        }
        return createTokenFamily(securityState.get().userId(), regionCode);
    }

    /**
     * Rotates a refresh token atomically and revokes the entire family on reuse.
     *
     * @param rawRefreshToken opaque browser token
     * @param rawRegionCode country selected by the client
     * @return newly issued access and refresh tokens
     */
    @Transactional
    public AuthenticationTokens refresh(String rawRefreshToken, String rawRegionCode) {
        requireToken(rawRefreshToken);
        String regionCode = regionCodePolicy.normalizeAndValidate(rawRegionCode);
        Instant now = clock.instant();
        String tokenHash = tokenHasher.hash(rawRefreshToken);
        UUID familyId = refreshTokenRepository.findFamilyIdByTokenHash(tokenHash)
                .orElseThrow(() -> new RefreshTokenException("Refresh token is invalid"));
        List<RefreshToken> family = refreshTokenRepository.findAllByFamilyIdForUpdate(familyId);
        RefreshToken current = family.stream()
                .filter(token -> tokenHash.equals(token.getTokenHash()))
                .findFirst()
                .orElseThrow(() -> new RefreshTokenException("Refresh token is invalid"));
        if (!current.isActive(now)) {
            revoke(family, now);
            log.warn("Refresh-token reuse or replay rejected for family {}", current.getFamilyId());
            throw new RefreshTokenException("Refresh token is no longer valid");
        }
        User tokenOwner = userRepository.findById(current.getUserId()).orElseThrow(() -> {
            revoke(family, now);
            return new RefreshTokenException("Refresh token owner is no longer valid");
        });
        String replacementRaw = randomRefreshToken();
        UUID replacementId = uuidGenerator.generate();
        RefreshToken replacement = RefreshToken.create(replacementId, current.getFamilyId(), current.getUserId(),
                tokenHasher.hash(replacementRaw), now, now.plus(properties.refreshTokenTtl()));
        refreshTokenRepository.save(replacement);
        current.rotate(replacementId, now);
        return new AuthenticationTokens(jwtService.issue(current.getUserId(), regionCode), replacementRaw);
    }

    /**
     * Revokes the complete token family associated with the presented token.
     * Unknown or absent tokens are treated as already logged out.
     *
     * @param rawRefreshToken opaque browser token, possibly null
     */
    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        Instant now = clock.instant();
        String tokenHash = tokenHasher.hash(rawRefreshToken);
        refreshTokenRepository.findFamilyIdByTokenHash(tokenHash)
                .ifPresent(familyId -> revokeFamily(familyId, now));
    }

    private AuthenticationTokens createTokenFamily(UUID userId, String requestRegion) {
        Instant now = clock.instant();
        String rawToken = randomRefreshToken();
        UUID familyId = uuidGenerator.generate();
        RefreshToken token = RefreshToken.create(uuidGenerator.generate(), familyId, userId,
                tokenHasher.hash(rawToken), now, now.plus(properties.refreshTokenTtl()));
        refreshTokenRepository.save(token);
        return new AuthenticationTokens(jwtService.issue(userId, requestRegion), rawToken);
    }

    private Optional<UserSecurityState> findCachedUser(String email) {
        try {
            return securityStateCache.findUserByEmail(email);
        } catch (RuntimeException exception) {
            log.warn("User security cache lookup failed; authentication will use the database");
            return Optional.empty();
        }
    }

    private void cacheUserAfterCommit(User user) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            cacheUser(user);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                cacheUser(user);
            }
        });
    }

    private void cacheUser(User user) {
        try {
            securityStateCache.putUser(toSecurityState(user));
        } catch (RuntimeException exception) {
            log.warn("Unable to cache user security state; authentication will continue");
        }
    }

    private void recordLoginAttempt(String email) {
        try {
            loginAttemptCounter.record(email);
        } catch (RuntimeException exception) {
            log.warn("Unable to record login attempt; authentication will continue");
        }
    }

    private static UserSecurityState toSecurityState(User user) {
        return new UserSecurityState(user.getId(), user.getEmail(), user.getPasswordHash(), user.getRegionCode());
    }

    private void revokeFamily(UUID familyId, Instant now) {
        revoke(refreshTokenRepository.findAllByFamilyIdForUpdate(familyId), now);
    }

    private static void revoke(List<RefreshToken> family, Instant now) {
        family.forEach(token -> token.revoke(now));
    }

    private static void requireToken(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new RefreshTokenException("Refresh token is required");
        }
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static String randomRefreshToken() {
        byte[] bytes = new byte[REFRESH_TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}

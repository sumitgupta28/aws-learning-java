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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceTest {
    private static final Instant NOW = Instant.parse("2026-03-04T05:06:07Z");

    private UserRepository userRepository;
    private RefreshTokenRepository refreshTokenRepository;
    private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;
    private JwtService jwtService;
    private TokenHasher tokenHasher;
    private UuidV7Generator uuidGenerator;
    private SecurityStateCache securityStateCache;
    private LoginAttemptCounter loginAttemptCounter;
    private AuthService service;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        refreshTokenRepository = mock(RefreshTokenRepository.class);
        passwordEncoder = mock(org.springframework.security.crypto.password.PasswordEncoder.class);
        jwtService = mock(JwtService.class);
        tokenHasher = mock(TokenHasher.class);
        uuidGenerator = mock(UuidV7Generator.class);
        securityStateCache = mock(SecurityStateCache.class);
        loginAttemptCounter = mock(LoginAttemptCounter.class);
        when(securityStateCache.findUserByEmail(any())).thenReturn(Optional.empty());
        when(passwordEncoder.encode(any())).thenReturn("argon2-hash");
        AuthProperties properties = new AuthProperties(null, null, "test-key", Duration.ofMinutes(15),
                Duration.ofDays(7), "refresh_token", "issuer");
        service = new AuthService(userRepository, refreshTokenRepository, passwordEncoder, jwtService,
                tokenHasher, uuidGenerator, securityStateCache, loginAttemptCounter, properties,
                new RegionCodePolicy(), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void duplicateRegistrationIsIgnoredAfterHashing() {
        when(userRepository.existsByEmail("person@example.com")).thenReturn(true);

        service.register(new RegisterRequest(" Person@Example.com ", "Valid-Password1!", " us "));

        verify(passwordEncoder).encode("Valid-Password1!");
        verify(userRepository, never()).save(any());
    }

    @Test
    void registrationPersistsSelectedNormalizedCountry() {
        when(userRepository.existsByEmail("person@example.com")).thenReturn(false);
        when(uuidGenerator.generate()).thenReturn(UUID.randomUUID());

        service.register(new RegisterRequest("person@example.com", "Valid-Password1!", " us "));

        ArgumentCaptor<User> user = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(user.capture());
        assertThat(user.getValue().getRegionCode()).isEqualTo("US");
    }

    @Test
    void loginCreatesNewTokenFamilyForValidCredentials() {
        UUID userId = UUID.randomUUID();
        User user = User.create(userId, "person@example.com", "stored-hash", "US", NOW);
        when(userRepository.findByEmail("person@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Valid-Password1!", "stored-hash")).thenReturn(true);
        when(uuidGenerator.generate()).thenReturn(UUID.randomUUID(), UUID.randomUUID());
        when(tokenHasher.hash(any())).thenReturn("sha256");
        when(jwtService.issue(userId, "US")).thenReturn("access-token");

        AuthenticationTokens tokens = service.login(new LoginRequest("person@example.com", "Valid-Password1!", "us"));

        assertThat(tokens.accessToken()).isEqualTo("access-token");
        assertThat(tokens.refreshToken()).isNotBlank();
        verify(refreshTokenRepository).save(any(RefreshToken.class));
    }

    @Test
    void loginUsesCachedSecurityStateWithoutDatabaseLookup() {
        UUID userId = UUID.randomUUID();
        when(securityStateCache.findUserByEmail("person@example.com")).thenReturn(Optional.of(
                new UserSecurityState(userId, "person@example.com", "stored-hash", "US")));
        when(passwordEncoder.matches("Valid-Password1!", "stored-hash")).thenReturn(true);
        when(uuidGenerator.generate()).thenReturn(UUID.randomUUID(), UUID.randomUUID());
        when(tokenHasher.hash(any())).thenReturn("sha256");
        when(jwtService.issue(userId, "US")).thenReturn("access-token");

        AuthenticationTokens tokens = service.login(new LoginRequest(
                "person@example.com", "Valid-Password1!", "US"));

        assertThat(tokens.accessToken()).isEqualTo("access-token");
        verify(userRepository, never()).findByEmail(any());
        verify(loginAttemptCounter).record("person@example.com");
    }

    @Test
    void cacheAndCounterFailuresDoNotChangeLoginResult() {
        UUID userId = UUID.randomUUID();
        User user = User.create(userId, "person@example.com", "stored-hash", "US", NOW);
        when(securityStateCache.findUserByEmail("person@example.com"))
                .thenThrow(new IllegalStateException("cache unavailable"));
        org.mockito.Mockito.doThrow(new IllegalStateException("counter unavailable"))
                .when(loginAttemptCounter).record("person@example.com");
        when(userRepository.findByEmail("person@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Valid-Password1!", "stored-hash")).thenReturn(true);
        when(uuidGenerator.generate()).thenReturn(UUID.randomUUID(), UUID.randomUUID());
        when(tokenHasher.hash(any())).thenReturn("sha256");
        when(jwtService.issue(userId, "US")).thenReturn("access-token");

        AuthenticationTokens tokens = service.login(new LoginRequest(
                "person@example.com", "Valid-Password1!", "US"));

        assertThat(tokens.accessToken()).isEqualTo("access-token");
        verify(refreshTokenRepository).save(any(RefreshToken.class));
    }

    @Test
    void invalidLoginAlwaysRunsPasswordVerification() {
        when(userRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());
        when(passwordEncoder.matches("not-a-password", "argon2-hash")).thenReturn(false);

        assertThatThrownBy(() -> service.login(new LoginRequest("missing@example.com", "not-a-password", "US")))
                .isInstanceOf(InvalidCredentialsException.class);

        verify(passwordEncoder).matches("not-a-password", "argon2-hash");
    }

    @Test
    void loginAllowsChangingCountryAndUsesItOnlyAsTokenContext() {
        UUID userId = UUID.randomUUID();
        User user = User.create(userId, "person@example.com", "stored-hash", "US", NOW);
        when(userRepository.findByEmail("person@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Valid-Password1!", "stored-hash")).thenReturn(true);
        when(uuidGenerator.generate()).thenReturn(UUID.randomUUID(), UUID.randomUUID());
        when(tokenHasher.hash(any())).thenReturn("sha256");
        when(jwtService.issue(userId, "CA")).thenReturn("access-token");

        AuthenticationTokens tokens = service.login(new LoginRequest(
                "person@example.com", "Valid-Password1!", " ca "));

        assertThat(tokens.accessToken()).isEqualTo("access-token");
        verify(passwordEncoder).matches("Valid-Password1!", "stored-hash");
        verify(refreshTokenRepository).save(any());
        verify(jwtService).issue(userId, "CA");
    }

    @Test
    void refreshRotatesTokenAndRevokesPreviousValue() {
        UUID familyId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID currentId = UUID.randomUUID();
        UUID replacementId = UUID.randomUUID();
        RefreshToken current = RefreshToken.create(currentId, familyId, userId, "old-hash",
                NOW.minusSeconds(60), NOW.plusSeconds(60));
        when(refreshTokenRepository.findFamilyIdByTokenHash("old-hash")).thenReturn(Optional.of(familyId));
        when(refreshTokenRepository.findAllByFamilyIdForUpdate(familyId)).thenReturn(List.of(current));
        when(userRepository.findById(userId)).thenReturn(Optional.of(
                User.create(userId, "person@example.com", "hash", "US", NOW)));
        when(uuidGenerator.generate()).thenReturn(replacementId);
        when(tokenHasher.hash(any())).thenReturn("new-hash");
        when(tokenHasher.hash("old-token")).thenReturn("old-hash");
        when(jwtService.issue(userId, "US")).thenReturn("new-access");

        AuthenticationTokens result = service.refresh("old-token", " us ");

        assertThat(result.accessToken()).isEqualTo("new-access");
        assertThat(current.getRevokedAt()).isEqualTo(NOW);
        assertThat(current.getReplacedById()).isEqualTo(replacementId);
        ArgumentCaptor<RefreshToken> replacement = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(replacement.capture());
        assertThat(replacement.getValue().getFamilyId()).isEqualTo(familyId);
    }

    @Test
    void refreshAllowsChangingCountryWithoutAffectingTokenAuthorization() {
        UUID familyId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID replacementId = UUID.randomUUID();
        RefreshToken current = RefreshToken.create(UUID.randomUUID(), familyId, userId, "old-hash",
                NOW.minusSeconds(60), NOW.plusSeconds(60));
        when(tokenHasher.hash("old-token")).thenReturn("old-hash");
        when(tokenHasher.hash(any())).thenReturn("new-hash");
        when(tokenHasher.hash("old-token")).thenReturn("old-hash");
        when(refreshTokenRepository.findFamilyIdByTokenHash("old-hash")).thenReturn(Optional.of(familyId));
        when(refreshTokenRepository.findAllByFamilyIdForUpdate(familyId)).thenReturn(List.of(current));
        when(userRepository.findById(userId)).thenReturn(Optional.of(
                User.create(userId, "person@example.com", "hash", "US", NOW)));
        when(uuidGenerator.generate()).thenReturn(replacementId);
        when(jwtService.issue(userId, "CA")).thenReturn("new-access");

        AuthenticationTokens result = service.refresh("old-token", " ca ");

        assertThat(result.accessToken()).isEqualTo("new-access");
        assertThat(current.getRevokedAt()).isEqualTo(NOW);
        assertThat(current.getReplacedById()).isEqualTo(replacementId);
        verify(refreshTokenRepository).save(any());
        verify(jwtService).issue(userId, "CA");
    }

    @Test
    void logoutRevokesEveryTokenInPresentedFamily() {
        UUID familyId = UUID.randomUUID();
        RefreshToken current = RefreshToken.create(UUID.randomUUID(), familyId, UUID.randomUUID(), "current-hash",
                NOW.minusSeconds(30), NOW.plusSeconds(60));
        RefreshToken older = RefreshToken.create(UUID.randomUUID(), familyId, current.getUserId(), "older-hash",
                NOW.minusSeconds(60), NOW.plusSeconds(60));
        when(tokenHasher.hash("current-token")).thenReturn("current-hash");
        when(refreshTokenRepository.findFamilyIdByTokenHash("current-hash")).thenReturn(Optional.of(familyId));
        when(refreshTokenRepository.findAllByFamilyIdForUpdate(familyId)).thenReturn(List.of(older, current));

        service.logout("current-token");

        assertThat(older.getRevokedAt()).isEqualTo(NOW);
        assertThat(current.getRevokedAt()).isEqualTo(NOW);
    }

    @Test
    void reusedTokenRevokesEveryTokenInFamily() {
        UUID familyId = UUID.randomUUID();
        RefreshToken reused = RefreshToken.create(UUID.randomUUID(), familyId, UUID.randomUUID(), "old-hash",
                NOW.minusSeconds(120), NOW.plusSeconds(60));
        reused.revoke(NOW.minusSeconds(30));
        RefreshToken activeReplacement = RefreshToken.create(
                UUID.randomUUID(), familyId, reused.getUserId(), "new-hash", NOW.minusSeconds(30),
                NOW.plusSeconds(60));
        when(tokenHasher.hash("old-token")).thenReturn("old-hash");
        when(refreshTokenRepository.findFamilyIdByTokenHash("old-hash")).thenReturn(Optional.of(familyId));
        when(refreshTokenRepository.findAllByFamilyIdForUpdate(familyId))
                .thenReturn(List.of(reused, activeReplacement));

        assertThatThrownBy(() -> service.refresh("old-token", "US")).isInstanceOf(RefreshTokenException.class);

        assertThat(activeReplacement.getRevokedAt()).isEqualTo(NOW);
        verify(userRepository, never()).findById(any());
    }
}

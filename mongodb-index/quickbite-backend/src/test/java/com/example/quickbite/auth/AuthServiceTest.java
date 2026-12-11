package com.example.quickbite.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.quickbite.auth.domain.LoginCode;
import com.example.quickbite.auth.repository.LoginCodeRepository;
import com.example.quickbite.auth.service.AuthService;
import com.example.quickbite.config.AppProperties;
import com.example.quickbite.exception.InvalidCodeException;
import com.example.quickbite.user.repository.UserRepository;
import com.example.quickbite.util.OtpGenerator;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class AuthServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    private final LoginCodeRepository repository = mock(LoginCodeRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final OtpGenerator otp = mock(OtpGenerator.class);
    private final AuthService service = new AuthService(repository, users, otp,
            new AppProperties(new AppProperties.Auth(300), new AppProperties.Cors(List.of())),
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void sendCodeStoresCodeAndReportsExpiry() {
        when(otp.sixDigits()).thenReturn("123456");
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        final var response = service.sendCode(" A@B.com ");
        assertThat(response.email()).isEqualTo("a@b.com");
        assertThat(response.code()).isEqualTo("123456");
        assertThat(response.expiresAt()).isEqualTo(NOW.plusSeconds(300));
    }

    @Test
    void verifyAcceptsFreshCodeAndConsumesIt() {
        final LoginCode code = LoginCode.builder().email("a@b.com").code("123456")
                .createdAt(NOW.minusSeconds(299)).build();
        when(repository.findFirstByEmailAndCodeOrderByCreatedAtDesc("a@b.com", "123456"))
                .thenReturn(Optional.of(code));
        assertThat(service.verifyCode("a@b.com", "123456").verified()).isTrue();
        verify(repository).delete(code);
    }

    @Test
    void verifyRejectsExpiredCode() {
        final LoginCode code = LoginCode.builder().email("a@b.com").code("123456")
                .createdAt(NOW.minusSeconds(301)).build();
        when(repository.findFirstByEmailAndCodeOrderByCreatedAtDesc("a@b.com", "123456"))
                .thenReturn(Optional.of(code));
        assertThatThrownBy(() -> service.verifyCode("a@b.com", "123456")).isInstanceOf(InvalidCodeException.class);
    }

    @Test
    void verifyRejectsUnknownCode() {
        when(repository.findFirstByEmailAndCodeOrderByCreatedAtDesc(any(), any())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.verifyCode("a@b.com", "000000")).isInstanceOf(InvalidCodeException.class);
    }
}

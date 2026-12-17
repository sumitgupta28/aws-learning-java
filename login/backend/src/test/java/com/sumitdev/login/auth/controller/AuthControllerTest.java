package com.sumitdev.login.auth.controller;

import com.sumitdev.login.auth.config.AuthProperties;
import com.sumitdev.login.auth.dto.LoginRequest;
import com.sumitdev.login.auth.service.AuthService;
import com.sumitdev.login.auth.service.AuthenticationTokens;
import com.sumitdev.login.auth.service.JwtService;
import com.sumitdev.login.auth.util.RefreshTokenCookieFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Duration;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthControllerTest {
    private AuthService authService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        authService = mock(AuthService.class);
        JwtService jwtService = mock(JwtService.class);
        when(jwtService.accessTokenTtlSeconds()).thenReturn(900L);
        RefreshTokenCookieFactory cookieFactory = new RefreshTokenCookieFactory(new AuthProperties(
                null, null, "test-key", Duration.ofMinutes(15), Duration.ofDays(7), "refresh_token", "issuer"));
        mockMvc = MockMvcBuilders.standaloneSetup(new AuthController(authService, jwtService, cookieFactory)).build();
    }

    @Test
    void loginReturnsAccessTokenAndSecureStrictRefreshCookie() throws Exception {
        when(authService.login(any(LoginRequest.class)))
                .thenReturn(new AuthenticationTokens("signed-access-token", "opaque-refresh-token"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"person@example.com","password":"Valid-Password1!","regionCode":" us "}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("signed-access-token"))
                .andExpect(jsonPath("$.expiresInSeconds").value(900))
                .andExpect(cookie().value("refresh_token", "opaque-refresh-token"))
                .andExpect(cookie().httpOnly("refresh_token", true))
                .andExpect(cookie().secure("refresh_token", true))
                .andExpect(cookie().sameSite("refresh_token", "Strict"));
    }

    @Test
    void registrationRejectsWeakPassword() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"person@example.com","password":"short","regionCode":"US"}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void loginRejectsCountryThatIsNotAnIsoAlphaTwoCode() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"person@example.com","password":"Valid-Password1!","regionCode":"ZZ"}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void refreshRequiresRegionHeader() throws Exception {
        mockMvc.perform(post("/api/v1/auth/refresh"))
                .andExpect(status().isBadRequest());
    }
}

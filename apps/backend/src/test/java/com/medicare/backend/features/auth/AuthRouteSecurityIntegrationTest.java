package com.medicare.backend.features.auth;

import com.medicare.backend.config.security.JwtService;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.auth.service.RefreshTokenSessionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {
        "spring.datasource.url=${test.datasource.url:jdbc:h2:mem:auth-route-security;MODE=PostgreSQL;DB_CLOSE_DELAY=-1}",
        "spring.datasource.driver-class-name=${test.datasource.driver:org.h2.Driver}",
        "spring.datasource.username=${test.datasource.username:sa}",
        "spring.datasource.password=${test.datasource.password:}",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "spring.data.redis.repositories.enabled=false",
        "app.jwt.secret=test-secret-that-is-long-enough-for-hmac-signing"
})
@AutoConfigureMockMvc
class AuthRouteSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private com.medicare.backend.features.auth.service.AuthRateLimitService rateLimitService;

    @MockBean
    private RefreshTokenSessionService refreshTokenSessionService;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private UserRepository userRepository;

    @Test
    void unauthenticatedCurrentUserRoutesReturnUnauthorized() throws Exception {
        mockMvc.perform(get("/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(put("/auth/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void publicLoginRouteReachesRequestValidation() throws Exception {
        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void publicArticleFeedV2RemainsPublicForClientRollout() throws Exception {
        mockMvc.perform(get("/articles/v2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void malformedBearerTokenCannotReachProtectedCurrentUserRoute() throws Exception {
        mockMvc.perform(get("/auth/me")
                        .header("Authorization", "Bearer malformed-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Vui lòng đăng nhập"));
    }

    @Test
    void malformedRefreshTokenReturnsClientErrorInsteadOfServerError() throws Exception {
        mockMvc.perform(post("/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"not-a-jwt\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Refresh token khong hop le"));
    }

    @Test
    void replayedValidRefreshTokenReturnsClientErrorAndRevokesAllSessions() throws Exception {
        User user = userRepository.saveAndFlush(User.builder()
                .email("refresh-replay-route@example.com")
                .passwordHash("hash")
                .fullName("Refresh Replay")
                .role(Role.USER)
                .isActive(true)
                .isVerified(false)
                .build());
        String refreshToken = jwtService.generateRefreshToken(user);
        when(refreshTokenSessionService.consume(any(User.class), eq(refreshToken))).thenReturn(false);

        mockMvc.perform(post("/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Refresh token khong hop le"));

        verify(refreshTokenSessionService).consume(any(User.class), eq(refreshToken));
        verify(refreshTokenSessionService).revokeAll(any(User.class));
    }

    @Test
    void unauthenticatedDomainRoutesReturnUnauthorizedBeforeBusinessLogic() throws Exception {
        mockMvc.perform(post("/appointments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(post("/health-profiles/7/medications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(get("/communities/v2"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(post("/posts/7/report")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"spam\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(get("/admin/reports"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
    }
}

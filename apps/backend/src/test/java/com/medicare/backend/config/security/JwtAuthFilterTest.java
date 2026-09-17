package com.medicare.backend.config.security;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JwtAuthFilterTest {

    @Mock
    private JwtService jwtService;

    @Mock
    private UserDetailsService userDetailsService;

    private SimpleMeterRegistry meterRegistry;
    private JwtAuthFilter filter;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        filter = new JwtAuthFilter(jwtService, userDetailsService, meterRegistry);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void doFilterInternal_absentHeader_continuesChainAndCreatesNoMetric() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilterInternal(request, response, chain);

        assertThat(chain.getRequest()).isSameAs(request);
        assertThat(meterRegistry.find("medicare.auth.jwt.validation").counter()).isNull();
        verifyNoInteractions(jwtService, userDetailsService);
    }

    @Test
    void doFilterInternal_nonBearerHeader_continuesChainAndCreatesNoMetric() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Basic credentials");
        MockFilterChain chain = new MockFilterChain();

        filter.doFilterInternal(request, new MockHttpServletResponse(), chain);

        assertThat(chain.getRequest()).isSameAs(request);
        assertThat(meterRegistry.find("medicare.auth.jwt.validation").counter()).isNull();
        verifyNoInteractions(jwtService, userDetailsService);
    }

    @Test
    void doFilterInternal_lowercaseBearerSchemeAuthenticatesNormally() throws ServletException, IOException {
        UserDetails user = User.withUsername("user@example.com")
                .password("hashed")
                .authorities("ROLE_USER")
                .build();
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "bearer valid-token");
        MockFilterChain chain = new MockFilterChain();

        when(jwtService.extractUsername("valid-token")).thenReturn("user@example.com");
        when(userDetailsService.loadUserByUsername("user@example.com")).thenReturn(user);
        when(jwtService.isAccessTokenValid("valid-token", user)).thenReturn(true);

        filter.doFilterInternal(request, new MockHttpServletResponse(), chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        assertThat(meterRegistry.get("medicare.auth.jwt.validation")
                .tag("outcome", "success").counter().count()).isEqualTo(1.0);
    }

    @Test
    void doFilterInternal_existingAuthentication_continuesChainAndCreatesNoMetric() throws ServletException, IOException {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("existing", null));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer ignored-token");
        MockFilterChain chain = new MockFilterChain();

        filter.doFilterInternal(request, new MockHttpServletResponse(), chain);

        assertThat(chain.getRequest()).isSameAs(request);
        assertThat(meterRegistry.find("medicare.auth.jwt.validation").counter()).isNull();
        verifyNoInteractions(jwtService, userDetailsService);
    }

    @Test
    void doFilterInternal_validAllowedToken_authenticatesAndRecordsSuccessMetric() throws ServletException, IOException {
        UserDetails user = User.withUsername("user@example.com")
                .password("hashed")
                .authorities("ROLE_USER")
                .build();
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer valid-token");
        MockFilterChain chain = new MockFilterChain();

        when(jwtService.extractUsername("valid-token")).thenReturn("user@example.com");
        when(userDetailsService.loadUserByUsername("user@example.com")).thenReturn(user);
        when(jwtService.isAccessTokenValid("valid-token", user)).thenReturn(true);

        filter.doFilterInternal(request, new MockHttpServletResponse(), chain);

        assertThat(chain.getRequest()).isSameAs(request);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        assertThat(meterRegistry.get("medicare.auth.jwt.validation")
                .tag("outcome", "success").counter().count()).isEqualTo(1.0);
        assertThat(meterRegistry.find("medicare.auth.jwt.validation")
                .tag("outcome", "rejected").counter()).isNull();
    }

    @Test
    void doFilterInternal_metricFailure_doesNotChangeAuthenticationOrChainBehavior()
            throws ServletException, IOException {
        MeterRegistry failingRegistry = mock(MeterRegistry.class);
        JwtAuthFilter filterWithFailingRegistry =
                new JwtAuthFilter(jwtService, userDetailsService, failingRegistry);
        UserDetails user = User.withUsername("user@example.com")
                .password("hashed")
                .authorities("ROLE_USER")
                .build();
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer valid-token");
        MockFilterChain chain = new MockFilterChain();

        when(jwtService.extractUsername("valid-token")).thenReturn("user@example.com");
        when(userDetailsService.loadUserByUsername("user@example.com")).thenReturn(user);
        when(jwtService.isAccessTokenValid("valid-token", user)).thenReturn(true);
        when(failingRegistry.counter("medicare.auth.jwt.validation", "outcome", "success"))
                .thenThrow(new IllegalStateException("registry unavailable"));

        filterWithFailingRegistry.doFilterInternal(request, new MockHttpServletResponse(), chain);

        assertThat(chain.getRequest()).isSameAs(request);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
    }

    @Test
    void doFilterInternal_doesNotAuthenticateDisabledUserWithStillValidToken() throws ServletException, IOException {
        UserDetails disabledUser = User.withUsername("locked@example.com")
                .password("hashed")
                .disabled(true)
                .authorities("ROLE_USER")
                .build();
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer valid-token");
        MockHttpServletResponse response = new MockHttpServletResponse();

        when(jwtService.extractUsername("valid-token")).thenReturn("locked@example.com");
        when(userDetailsService.loadUserByUsername("locked@example.com")).thenReturn(disabledUser);
        when(jwtService.isAccessTokenValid("valid-token", disabledUser)).thenReturn(true);

        MockFilterChain chain = new MockFilterChain();
        filter.doFilterInternal(request, response, chain);

        assertThat(chain.getRequest()).isSameAs(request);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(meterRegistry.get("medicare.auth.jwt.validation")
                .tag("outcome", "rejected").counter().count()).isEqualTo(1.0);
        assertThat(meterRegistry.find("medicare.auth.jwt.validation")
                .tag("outcome", "success").counter()).isNull();
    }

    @Test
    void doFilterInternal_invalidToken_remainsUnauthenticatedAndRecordsRejectedMetric() throws ServletException, IOException {
        UserDetails user = User.withUsername("user@example.com")
                .password("hashed")
                .authorities("ROLE_USER")
                .build();
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer invalid-token");
        MockFilterChain chain = new MockFilterChain();

        when(jwtService.extractUsername("invalid-token")).thenReturn("user@example.com");
        when(userDetailsService.loadUserByUsername("user@example.com")).thenReturn(user);
        when(jwtService.isAccessTokenValid("invalid-token", user)).thenReturn(false);

        filter.doFilterInternal(request, new MockHttpServletResponse(), chain);

        assertThat(chain.getRequest()).isSameAs(request);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(meterRegistry.get("medicare.auth.jwt.validation")
                .tag("outcome", "rejected").counter().count()).isEqualTo(1.0);
        assertThat(meterRegistry.find("medicare.auth.jwt.validation")
                .tag("outcome", "success").counter()).isNull();
    }

    @Test
    void doFilterInternal_extractUsernameThrowsException_continuesChainAndRecordsRejectedMetric()
            throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer malformed-token");
        MockFilterChain chain = new MockFilterChain();

        when(jwtService.extractUsername("malformed-token"))
                .thenThrow(new RuntimeException("sensitive parser detail"));

        filter.doFilterInternal(request, new MockHttpServletResponse(), chain);

        assertThat(chain.getRequest()).isSameAs(request);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(meterRegistry.get("medicare.auth.jwt.validation")
                .tag("outcome", "rejected").counter().count()).isEqualTo(1.0);
        assertThat(meterRegistry.find("medicare.auth.jwt.validation")
                .tag("outcome", "success").counter()).isNull();
    }
}

package com.carenest.backend.core.observability;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:actuator-security;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "spring.data.redis.repositories.enabled=false",
        "app.jwt.secret=test-secret-that-is-long-enough-for-hmac-signing"
})
@AutoConfigureMockMvc
class ActuatorHealthSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean(name = "redisHealthIndicator")
    private HealthIndicator redisHealthIndicator;

    @BeforeEach
    void setUpRedisMock() {
        given(redisHealthIndicator.health()).willReturn(Health.up().build());
    }

    @Test
    @DisplayName("Public actuator health endpoint should return 200 and include request correlation header")
    void publicHealthEndpointShouldReturnOk() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(header().exists("X-Request-Id"));
    }

    @Test
    @DisplayName("Public actuator liveness group should return 200 OK")
    void publicLivenessEndpointShouldReturnOk() throws Exception {
        mockMvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(header().exists("X-Request-Id"));
    }

    @Test
    @DisplayName("Public actuator readiness group should return 200 OK")
    void publicReadinessEndpointShouldReturnOk() throws Exception {
        mockMvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(header().exists("X-Request-Id"));
    }

    @Test
    @DisplayName("Sensitive actuator env endpoint should be unauthorized / protected")
    void sensitiveEnvEndpointShouldBeUnauthorized() throws Exception {
        mockMvc.perform(get("/actuator/env"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Should echo valid inbound X-Request-Id header on actuator endpoint")
    void shouldEchoInboundRequestId() throws Exception {
        String testRequestId = "test-correlation-id-999";
        mockMvc.perform(get("/actuator/health")
                        .header("X-Request-Id", testRequestId))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Request-Id", testRequestId));
    }
}

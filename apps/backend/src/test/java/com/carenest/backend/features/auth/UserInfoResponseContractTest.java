package com.carenest.backend.features.auth;

import com.carenest.backend.features.auth.dto.response.UserInfoResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class UserInfoResponseContractTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void responseDoesNotAdvertiseUnsupportedEmailVerificationState() {
        UserInfoResponse response = new UserInfoResponse();
        response.setId(42L);
        response.setEmail("patient@example.com");
        response.setRole("USER");

        JsonNode json = objectMapper.valueToTree(response);

        assertEquals("patient@example.com", json.get("email").asText());
        assertFalse(json.has("isVerified"));
        assertFalse(json.has("verified"));
    }
}

package com.medicare.backend.features.healthprofile.entity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HealthProfileVersionTest {

    @Test
    void healthProfileBuilder_defaultsVersionToZero() {
        HealthProfile profile = HealthProfile.builder()
                .fullName("Test Version")
                .build();

        assertEquals(0L, profile.getVersion());
    }

    @Test
    void healthProfileNoArgsConstructor_allowsVersionValue() {
        HealthProfile profile = new HealthProfile();
        profile.setVersion(5L);

        assertEquals(5L, profile.getVersion());
    }
}

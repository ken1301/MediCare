package com.carenest.backend.features.auth.support;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class EmailCanonicalizerTest {
    @Test
    void canonicalizeTrimsAndLowercasesWithLocaleIndependentRules() {
        assertEquals("patient@example.com", EmailCanonicalizer.canonicalize(" Patient@Example.COM "));
        assertNull(EmailCanonicalizer.canonicalize(null));
    }
}

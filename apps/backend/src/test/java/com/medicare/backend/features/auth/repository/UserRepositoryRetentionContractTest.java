package com.medicare.backend.features.auth.repository;

import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Query;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertTrue;

class UserRepositoryRetentionContractTest {

    @Test
    void expiredResetTokens_areClearedAtTheExactExpiryBoundary() throws NoSuchMethodException {
        Method method = UserRepository.class.getMethod("clearExpiredResetPasswordTokens", java.time.Instant.class);
        Query query = method.getAnnotation(Query.class);

        assertTrue(query != null, "Reset-token cleanup must remain an explicit JPQL update");
        assertTrue(query.value().contains("u.resetPasswordExpiry <= :cutoff"),
                "A token at the expiry instant is already expired and must be purged");
    }
}
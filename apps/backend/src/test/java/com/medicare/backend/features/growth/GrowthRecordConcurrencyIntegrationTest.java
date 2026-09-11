package com.medicare.backend.features.growth;

import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.AuthProvider;
import com.medicare.backend.features.auth.enums.Gender;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.growth.dto.request.GrowthRecordCreateRequest;
import com.medicare.backend.features.growth.entity.GrowthRecord;
import com.medicare.backend.features.growth.repository.GrowthRecordRepository;
import com.medicare.backend.features.growth.service.GrowthRecordService;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "spring.datasource.url=${test.datasource.url:jdbc:h2:mem:growth-record-concurrency;MODE=PostgreSQL;DB_CLOSE_DELAY=-1}",
        "spring.datasource.driver-class-name=${test.datasource.driver:org.h2.Driver}",
        "spring.datasource.username=${test.datasource.username:sa}",
        "spring.datasource.password=${test.datasource.password:}",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.database-platform=${test.jpa.database-platform:org.hibernate.dialect.H2Dialect}",
        "spring.jpa.properties.hibernate.dialect=${test.hibernate.dialect:org.hibernate.dialect.H2Dialect}",
        "spring.flyway.enabled=false",
        "spring.data.redis.repositories.enabled=false",
        "app.jwt.secret=test-secret-that-is-long-enough-for-hmac-signing"
})
class GrowthRecordConcurrencyIntegrationTest {

    private static final LocalDate RECORD_DATE = LocalDate.of(2025, 6, 15);

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private HealthProfileRepository healthProfileRepository;

    @Autowired
    private GrowthRecordRepository growthRecordRepository;

    @Autowired
    private GrowthRecordService growthRecordService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void concurrentSameDayUpsertsSerializeOnHealthProfileLock() throws Exception {
        User owner = userRepository.saveAndFlush(User.builder()
                .email("growth-concurrency@example.com")
                .passwordHash("test-hash")
                .fullName("Growth concurrency owner")
                .gender(Gender.OTHER)
                .role(Role.USER)
                .authProvider(AuthProvider.LOCAL)
                .isVerified(true)
                .isActive(true)
                .build());
        HealthProfile profile = healthProfileRepository.saveAndFlush(HealthProfile.builder()
                .user(owner)
                .fullName("Growth concurrency profile")
                .dateOfBirth(LocalDate.of(1990, 1, 1))
                .gender(Gender.OTHER)
                .isChild(false)
                .build());

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> first = executor.submit(() -> addRecordInTransaction(
                    owner, profile.getId(), new BigDecimal("70.0"), new BigDecimal("170.0"), ready, start));
            Future<?> second = executor.submit(() -> addRecordInTransaction(
                    owner, profile.getId(), new BigDecimal("71.0"), new BigDecimal("171.0"), ready, start));

            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            first.get(20, TimeUnit.SECONDS);
            second.get(20, TimeUnit.SECONDS);
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
            SecurityContextHolder.clearContext();
        }

        GrowthRecord record = growthRecordRepository
                .findByHealthProfileIdAndRecordDate(profile.getId(), RECORD_DATE)
                .orElseThrow();
        assertEquals(1, growthRecordRepository.findByHealthProfileIdOrderByRecordDateAscIdAsc(profile.getId()).size());
        assertTrue(record.getWeightKg().compareTo(new BigDecimal("70.0")) == 0
                || record.getWeightKg().compareTo(new BigDecimal("71.0")) == 0);
        assertTrue(record.getHeightCm().compareTo(new BigDecimal("170.0")) == 0
                || record.getHeightCm().compareTo(new BigDecimal("171.0")) == 0);
    }

    private void addRecordInTransaction(
            User owner,
            Long profileId,
            BigDecimal weight,
            BigDecimal height,
            CountDownLatch ready,
            CountDownLatch start
    ) {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(owner.getEmail(), "integration-test", List.of()));
        ready.countDown();
        try {
            assertTrue(start.await(10, TimeUnit.SECONDS));
            new TransactionTemplate(transactionManager).executeWithoutResult(status ->
                    growthRecordService.addRecord(profileId, GrowthRecordCreateRequest.builder()
                            .recordDate(RECORD_DATE)
                            .weightKg(weight)
                            .heightCm(height)
                            .build()));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Concurrency test interrupted", exception);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}

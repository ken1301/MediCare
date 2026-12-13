package com.medicare.backend.features.medication;

import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.AuthProvider;
import com.medicare.backend.features.auth.enums.Gender;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.cabinet.entity.CabinetMedicine;
import com.medicare.backend.features.cabinet.entity.MedicineCabinet;
import com.medicare.backend.features.cabinet.repository.CabinetMedicineRepository;
import com.medicare.backend.features.cabinet.repository.MedicineCabinetRepository;
import com.medicare.backend.features.family.entity.Family;
import com.medicare.backend.features.family.entity.FamilyMember;
import com.medicare.backend.features.family.enums.FamilyRole;
import com.medicare.backend.features.family.repository.FamilyMemberRepository;
import com.medicare.backend.features.family.repository.FamilyRepository;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import com.medicare.backend.features.medication.dto.request.CheckInMedicationRequest;
import com.medicare.backend.features.medication.entity.Medication;
import com.medicare.backend.features.medication.entity.MedicationLog;
import com.medicare.backend.features.medication.enums.MedicationFrequency;
import com.medicare.backend.features.medication.enums.MedicationLogStatus;
import com.medicare.backend.features.medication.enums.MedicationStatus;
import com.medicare.backend.features.medication.enums.MedicineUnit;
import com.medicare.backend.features.medication.repository.MedicationLogRepository;
import com.medicare.backend.features.medication.repository.MedicationRepository;
import com.medicare.backend.features.medication.service.MedicationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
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
        "spring.datasource.url=${test.datasource.url:jdbc:h2:mem:medication-check-in-concurrency;MODE=PostgreSQL;DB_CLOSE_DELAY=-1}",
        "spring.datasource.driver-class-name=${test.datasource.driver:org.h2.Driver}",
        "spring.datasource.username=${test.datasource.username:sa}",
        "spring.datasource.password=${test.datasource.password:}",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.database-platform=${test.jpa.database-platform:org.hibernate.dialect.H2Dialect}",
        "spring.jpa.properties.hibernate.dialect=${test.hibernate.dialect:org.hibernate.dialect.H2Dialect}",
        "spring.flyway.enabled=false",
        "spring.data.redis.repositories.enabled=false",
        "spring.cache.type=none",
        "app.jwt.secret=test-secret-that-is-long-enough-for-hmac-signing"
})
class MedicationCheckInConcurrencyIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private FamilyRepository familyRepository;

    @Autowired
    private FamilyMemberRepository familyMemberRepository;

    @Autowired
    private HealthProfileRepository healthProfileRepository;

    @Autowired
    private MedicineCabinetRepository medicineCabinetRepository;

    @Autowired
    private CabinetMedicineRepository cabinetMedicineRepository;

    @Autowired
    private MedicationRepository medicationRepository;

    @Autowired
    private MedicationLogRepository medicationLogRepository;

    @Autowired
    private MedicationService medicationService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void concurrentTakenCheckInsDeductStockOnlyOnce() throws Exception {
        User owner = userRepository.saveAndFlush(User.builder()
                .email("medication-race-owner@example.com")
                .passwordHash("test-hash")
                .fullName("Medication race owner")
                .gender(Gender.OTHER)
                .role(Role.USER)
                .authProvider(AuthProvider.LOCAL)
                .isVerified(true)
                .isActive(true)
                .build());
        Family family = familyRepository.saveAndFlush(Family.builder()
                .name("Medication race family")
                .owner(owner)
                .build());
        familyMemberRepository.saveAndFlush(FamilyMember.builder()
                .family(family)
                .user(owner)
                .role(FamilyRole.OWNER)
                .build());
        HealthProfile profile = healthProfileRepository.saveAndFlush(HealthProfile.builder()
                .user(owner)
                .family(family)
                .fullName("Medication race profile")
                .gender(Gender.OTHER)
                .isChild(false)
                .build());
        MedicineCabinet cabinet = medicineCabinetRepository.saveAndFlush(MedicineCabinet.builder()
                .family(family)
                .name("Medication race cabinet")
                .build());
        CabinetMedicine stock = cabinetMedicineRepository.saveAndFlush(CabinetMedicine.builder()
                .cabinet(cabinet)
                .medicineName("Race tablet")
                .quantity(new BigDecimal("2.000"))
                .inventoryUnit(MedicineUnit.TABLET)
                .build());
        Medication medication = medicationRepository.saveAndFlush(Medication.builder()
                .healthProfile(profile)
                .medicineName("Race tablet")
                .doseQuantity(BigDecimal.ONE)
                .doseUnit(MedicineUnit.TABLET)
                .frequency(MedicationFrequency.ONCE_DAILY)
                .timesPerDay(1)
                .startDate(LocalDate.now())
                .status(MedicationStatus.ACTIVE)
                .build());
        MedicationLog log = medicationLogRepository.saveAndFlush(MedicationLog.builder()
                .medication(medication)
                .scheduledTime(Instant.now())
                .status(MedicationLogStatus.PENDING)
                .isNotified(false)
                .build());

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> first = executor.submit(() -> checkInInTransaction(owner, log.getId(), ready, start));
            Future<?> second = executor.submit(() -> checkInInTransaction(owner, log.getId(), ready, start));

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

        MedicationLog savedLog = medicationLogRepository.findById(log.getId()).orElseThrow();
        CabinetMedicine savedStock = cabinetMedicineRepository.findById(stock.getId()).orElseThrow();
        assertEquals(MedicationLogStatus.TAKEN, savedLog.getStatus());
        assertEquals(new BigDecimal("1.000"), savedStock.getQuantity());
        assertEquals(stock.getId(), savedLog.getStockCabinetMedicineId());
        assertTrue(savedLog.getStockDeductedQuantity().compareTo(BigDecimal.ONE) == 0);

        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(owner.getEmail(), "integration-test", List.of()));
        for (int retry = 0; retry < 2; retry++) {
            medicationService.checkInMedicationLog(log.getId(),
                    CheckInMedicationRequest.builder().status(MedicationLogStatus.SKIPPED).build());
        }
        assertEquals(new BigDecimal("2.000"), cabinetMedicineRepository.findById(stock.getId()).orElseThrow().getQuantity());
        assertEquals(MedicationLogStatus.SKIPPED, medicationLogRepository.findById(log.getId()).orElseThrow().getStatus());
    }

    private void checkInInTransaction(
            User owner,
            Long logId,
            CountDownLatch ready,
            CountDownLatch start
    ) {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(owner.getEmail(), "integration-test", List.of()));
        ready.countDown();
        try {
            assertTrue(start.await(10, TimeUnit.SECONDS));
            new TransactionTemplate(transactionManager).executeWithoutResult(status ->
                    medicationService.checkInMedicationLog(logId,
                            CheckInMedicationRequest.builder().status(MedicationLogStatus.TAKEN).build()));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Concurrency test interrupted", exception);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}

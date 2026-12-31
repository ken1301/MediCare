package com.medicare.backend.config.database;

import com.medicare.backend.features.doctorverification.entity.DoctorVerification;
import com.medicare.backend.features.doctorverification.entity.DoctorVerificationAudit;
import com.medicare.backend.features.doctorverification.enums.VerificationStatus;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.entity.ProfilePrivacyGrant;
import com.medicare.backend.features.healthprofile.enums.PrivacyAccessLevel;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.mockito.invocation.InvocationOnMock;
import org.mockito.stubbing.Answer;
import org.springframework.data.domain.Page;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The QA seeder runs on every backend start of the demo stack. It must add its
 * fixtures without deleting what people entered, such as medications saved
 * from a scanned prescription.
 */
class DatabaseSeederTest {

    private static final Set<String> USER_DATA_REPOSITORIES = Set.of(
            "MedicationRepository",
            "MedicationLogRepository",
            "VaccinationRecordRepository",
            "VaccinationDoseRepository");

    @Test
    void seedingFamiliesNeverDeletesMedicationsOrVaccinations() throws Exception {
        List<Object> mocks = seedFamilies(null);

        List<String> deletions = mocks.stream()
                .filter(mock -> USER_DATA_REPOSITORIES.contains(typeName(mock)))
                .flatMap(mock -> Mockito.mockingDetails(mock).getInvocations().stream())
                .map(invocation -> invocation.getMethod().getName())
                .filter(name -> name.startsWith("delete"))
                .collect(Collectors.toList());
        assertEquals(List.of(), deletions);
        assertTrue(mocks.stream().anyMatch(mock -> !Mockito.mockingDetails(mock).getInvocations().isEmpty()),
                "the seeder should have run against the repositories");
    }

    @Test
    void personalProfilesAreSharedViewOnlyWithTheirFamiliesLikeTheJoinFlow() throws Exception {
        List<Object> mocks = seedFamilies(null);

        List<ProfilePrivacyGrant> grants = savedGrants(mocks);
        // patient@ in family A (owner) and B (member); family@ in B (owner).
        assertEquals(3, grants.size());
        assertTrue(grants.stream().allMatch(grant -> grant.getAccessLevel() == PrivacyAccessLevel.VIEW));
        assertTrue(grants.stream().allMatch(grant -> grant.getProfile().getFamily() == null
                && !Boolean.TRUE.equals(grant.getProfile().getIsChild())));
        assertEquals(Set.of("Gia dinh A", "Gia dinh B"),
                grants.stream().map(grant -> grant.getFamily().getName()).collect(Collectors.toSet()));
    }

    @Test
    void aSharingTheUserRevokedIsNotGrantedAgain() throws Exception {
        ProfilePrivacyGrant revoked = ProfilePrivacyGrant.builder()
                .accessLevel(PrivacyAccessLevel.VIEW)
                .revokedAt(Instant.parse("2026-12-01T00:00:00Z"))
                .build();

        List<Object> mocks = seedFamilies(revoked);

        assertEquals(List.of(), savedGrants(mocks));
    }

    @Test
    void profilesPeopleAlreadyEditedKeepTheirDetails() throws Exception {
        HealthProfile edited = HealthProfile.builder()
                .user(user(1L, "patient@rn-local.example.test"))
                .fullName("Ten da sua")
                .allergies("Di ung penicillin")
                .chronicDiseases("Hen suyen")
                .notes("Ghi chu cua nguoi dung")
                .isChild(false)
                .build();
        edited.setId(77L);

        seedFamilies(null, List.of(edited));

        assertEquals("Ten da sua", edited.getFullName());
        assertEquals("Di ung penicillin", edited.getAllergies());
        assertEquals("Hen suyen", edited.getChronicDiseases());
        assertEquals("Ghi chu cua nguoi dung", edited.getNotes());
    }

    @Test
    void theOldUnaccentedSpecialtyIsCorrectedWithANewApproval() throws Exception {
        DoctorVerification verification = generalDoctor("Da khoa", "VNC-789012");

        List<DoctorVerificationAudit> audits = ensureGeneralDoctor(verification);

        assertEquals("Đa khoa", verification.getSpecialty());
        // Booking needs the latest approval to match the specialty.
        assertEquals(List.of("Đa khoa"),
                audits.stream().map(DoctorVerificationAudit::getEvidenceSpecialty).toList());
    }

    @Test
    void aSpecialtyOrCertificateSomeoneElseEnteredIsKept() throws Exception {
        DoctorVerification otherSpecialty = generalDoctor("Tim mạch", "VNC-789012");
        DoctorVerification otherCertificate = generalDoctor("Da khoa", "VNC-1");

        ensureGeneralDoctor(otherSpecialty);
        ensureGeneralDoctor(otherCertificate);

        assertEquals("Tim mạch", otherSpecialty.getSpecialty());
        assertEquals("Da khoa", otherCertificate.getSpecialty());
    }

    private static DoctorVerification generalDoctor(String specialty, String certificate) {
        DoctorVerification verification = new DoctorVerification();
        verification.setId(2L);
        verification.setSpecialty(specialty);
        verification.setHospitalName("Benh vien MediCare");
        verification.setCertificationNumber(certificate);
        verification.setDocumentUrl("https://example.com/document.jpg");
        verification.setStatus(VerificationStatus.APPROVED);
        verification.setCredentialValidUntil(LocalDate.now().plusMonths(6));
        return verification;
    }

    /** Runs the doctor step with the values the seeder itself uses; returns the approvals it added. */
    private static List<DoctorVerificationAudit> ensureGeneralDoctor(DoctorVerification existing) throws Exception {
        List<DoctorVerificationAudit> audits = new ArrayList<>();
        Constructor<?> constructor = DatabaseSeeder.class.getDeclaredConstructors()[0];
        Answer<Object> answer = invocation -> {
            if (invocation.getMethod().getName().equals("findByUserId")) {
                return Optional.of(existing);
            }
            if (invocation.getMethod().getName().equals("save")) {
                if (invocation.getArgument(0) instanceof DoctorVerificationAudit audit) {
                    audits.add(audit);
                }
                return invocation.getArgument(0);
            }
            return invocation.getMethod().getReturnType() == Optional.class
                    ? Optional.empty() : Mockito.RETURNS_DEFAULTS.answer(invocation);
        };
        Object[] arguments = java.util.Arrays.stream(constructor.getParameterTypes())
                .map(type -> type == QaDemoSeedProperties.class
                        ? new QaDemoSeedProperties() : Mockito.mock(type, answer))
                .toArray();
        Method ensure = DatabaseSeeder.class.getDeclaredMethod("ensureGeneralDoctor", User.class, User.class);
        ensure.setAccessible(true);
        ensure.invoke(constructor.newInstance(arguments), user(1L, "admin@rn-local.example.test"),
                user(5L, "doctor@rn-local.example.test"));
        return audits;
    }

    private static List<Object> seedFamilies(ProfilePrivacyGrant existingGrant) throws Exception {
        return seedFamilies(existingGrant, List.of());
    }

    /** Runs the family and profile step; the later booking step needs a real database. */
    private static List<Object> seedFamilies(ProfilePrivacyGrant existingGrant,
                                             List<HealthProfile> existingProfiles) throws Exception {
        Constructor<?> constructor = DatabaseSeeder.class.getDeclaredConstructors()[0];
        Object[] arguments = new Object[constructor.getParameterCount()];
        List<Object> mocks = new ArrayList<>();
        Answer<Object> answer = new RepositoryLikeAnswer(existingGrant, existingProfiles);
        Class<?>[] types = constructor.getParameterTypes();
        for (int i = 0; i < types.length; i++) {
            if (types[i] == QaDemoSeedProperties.class) {
                arguments[i] = new QaDemoSeedProperties();
            } else {
                arguments[i] = Mockito.mock(types[i], answer);
                mocks.add(arguments[i]);
            }
        }
        DatabaseSeeder seeder = (DatabaseSeeder) constructor.newInstance(arguments);
        Method seedFamilies = DatabaseSeeder.class.getDeclaredMethod(
                "seedFamiliesAndProfiles", User.class, User.class);
        seedFamilies.setAccessible(true);
        seedFamilies.invoke(seeder, user(1L, "patient@rn-local.example.test"), user(2L, "family@rn-local.example.test"));
        return mocks;
    }

    private static List<ProfilePrivacyGrant> savedGrants(List<Object> mocks) {
        return mocks.stream()
                .filter(mock -> typeName(mock).equals("ProfilePrivacyGrantRepository"))
                .flatMap(mock -> Mockito.mockingDetails(mock).getInvocations().stream())
                .filter(invocation -> invocation.getMethod().getName().startsWith("save"))
                .map(invocation -> (ProfilePrivacyGrant) invocation.getArgument(0))
                .collect(Collectors.toList());
    }

    private static String typeName(Object mock) {
        return Mockito.mockingDetails(mock).getMockCreationSettings().getTypeToMock().getSimpleName();
    }

    private static User user(Long id, String email) {
        User user = User.builder().email(email).fullName("Synthetic").role(Role.USER).build();
        user.setId(id);
        return user;
    }

    /** Saves return the entity with an id; lookups find nothing. */
    private static final class RepositoryLikeAnswer implements Answer<Object> {
        private final AtomicLong ids = new AtomicLong(1000);
        private final ProfilePrivacyGrant existingGrant;
        private final List<HealthProfile> existingProfiles;

        RepositoryLikeAnswer(ProfilePrivacyGrant existingGrant, List<HealthProfile> existingProfiles) {
            this.existingGrant = existingGrant;
            this.existingProfiles = existingProfiles;
        }

        @Override
        public Object answer(InvocationOnMock invocation) throws Throwable {
            Method method = invocation.getMethod();
            Class<?> type = method.getReturnType();
            if (method.getName().startsWith("save") && invocation.getArguments().length == 1) {
                Object entity = invocation.getArgument(0);
                if (entity instanceof Iterable<?> iterable) {
                    iterable.forEach(this::assignId);
                } else {
                    assignId(entity);
                }
                return entity;
            }
            if (existingGrant != null && method.getName().equals("findAllByFamilyIdAndProfileIdIn")) {
                return new ArrayList<>(List.of(existingGrant));
            }
            if (method.getName().equals("findAll") && invocation.getArguments().length == 0
                    && typeName(invocation.getMock()).equals("HealthProfileRepository")) {
                return new ArrayList<>(existingProfiles);
            }
            if (type == Optional.class) {
                return Optional.empty();
            }
            if (Page.class.isAssignableFrom(type)) {
                return Page.empty();
            }
            if (type == Set.class) {
                return Set.of();
            }
            if (type == Map.class) {
                return Map.of();
            }
            if (Collection.class.isAssignableFrom(type) || type == Iterable.class) {
                return new ArrayList<>();
            }
            if (type == String.class) {
                return "encoded";
            }
            return Mockito.RETURNS_DEFAULTS.answer(invocation);
        }

        private void assignId(Object entity) {
            if (entity == null) {
                return;
            }
            try {
                Method getter = entity.getClass().getMethod("getId");
                if (getter.invoke(entity) == null && getter.getReturnType() == Long.class) {
                    entity.getClass().getMethod("setId", Long.class).invoke(entity, ids.incrementAndGet());
                }
            } catch (ReflectiveOperationException noId) {
                // Not an entity with a Long id.
            }
        }
    }
}

package com.medicare.backend.config.database;

import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.mockito.invocation.InvocationOnMock;
import org.mockito.stubbing.Answer;
import org.springframework.data.domain.Page;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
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
        QaDemoSeedProperties properties = new QaDemoSeedProperties();

        Constructor<?> constructor = DatabaseSeeder.class.getDeclaredConstructors()[0];
        Object[] arguments = new Object[constructor.getParameterCount()];
        List<Object> mocks = new ArrayList<>();
        Answer<Object> answer = new RepositoryLikeAnswer();
        Class<?>[] types = constructor.getParameterTypes();
        for (int i = 0; i < types.length; i++) {
            if (types[i] == QaDemoSeedProperties.class) {
                arguments[i] = properties;
            } else {
                arguments[i] = Mockito.mock(types[i], answer);
                mocks.add(arguments[i]);
            }
        }
        DatabaseSeeder seeder = (DatabaseSeeder) constructor.newInstance(arguments);

        // The family and profile step is where the old "clear mock data"
        // block lived; the later booking step needs a real database.
        Method seedFamilies = DatabaseSeeder.class.getDeclaredMethod(
                "seedFamiliesAndProfiles", User.class, User.class);
        seedFamilies.setAccessible(true);
        seedFamilies.invoke(seeder, user(1L, "patient@rn-local.example.test"), user(2L, "family@rn-local.example.test"));

        List<String> deletions = mocks.stream()
                .filter(mock -> USER_DATA_REPOSITORIES.contains(
                        Mockito.mockingDetails(mock).getMockCreationSettings().getTypeToMock().getSimpleName()))
                .flatMap(mock -> Mockito.mockingDetails(mock).getInvocations().stream())
                .map(invocation -> invocation.getMethod().getName())
                .filter(name -> name.startsWith("delete"))
                .collect(Collectors.toList());
        assertEquals(List.of(), deletions);
        assertTrue(mocks.stream().anyMatch(mock -> !Mockito.mockingDetails(mock).getInvocations().isEmpty()),
                "the seeder should have run against the repositories");
    }

    private static User user(Long id, String email) {
        User user = User.builder().email(email).fullName("Synthetic").role(Role.USER).build();
        user.setId(id);
        return user;
    }

    /** Saves return the entity with an id; lookups find nothing. */
    private static final class RepositoryLikeAnswer implements Answer<Object> {
        private final AtomicLong ids = new AtomicLong(1000);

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

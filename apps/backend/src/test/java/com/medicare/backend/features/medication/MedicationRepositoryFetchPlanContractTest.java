package com.medicare.backend.features.medication;

import com.medicare.backend.features.medication.repository.MedicationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.EntityGraph;

import java.lang.reflect.Method;
import org.springframework.data.domain.Pageable;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MedicationRepositoryFetchPlanContractTest {

    @Test
    void pagedProfileMedicationsFetchHealthProfileForResponseMapping() throws NoSuchMethodException {
        Method method = MedicationRepository.class.getMethod(
                "findAllByHealthProfileId", Long.class, Pageable.class);
        EntityGraph graph = method.getAnnotation(EntityGraph.class);

        assertNotNull(graph);
        assertTrue(Arrays.asList(graph.attributePaths()).contains("healthProfile"));
    }
}

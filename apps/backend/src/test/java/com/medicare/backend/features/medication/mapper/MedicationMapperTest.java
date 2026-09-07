package com.medicare.backend.features.medication.mapper;

import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.medication.dto.response.MedicationLogResponse;
import com.medicare.backend.features.medication.entity.Medication;
import com.medicare.backend.features.medication.entity.MedicationLog;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mapstruct.factory.Mappers.getMapper;

class MedicationMapperTest {

    private final MedicationMapper mapper = getMapper(MedicationMapper.class);

    @Test
    void medicationLogResponseIncludesOwningHealthProfileId() {
        HealthProfile profile = HealthProfile.builder().build();
        profile.setId(42L);
        Medication medication = Medication.builder()
                .healthProfile(profile)
                .build();
        medication.setId(7L);
        MedicationLog log = MedicationLog.builder()
                .medication(medication)
                .build();
        log.setId(9L);

        MedicationLogResponse response = mapper.toMedicationLogResponse(log);

        assertEquals(9L, response.getId());
        assertEquals(7L, response.getMedicationId());
        assertEquals(42L, response.getHealthProfileId());
    }
}
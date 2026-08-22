package com.medicare.backend.features.vaccination.entity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VaccinationDoseVersionTest {

    @Test
    void newVaccinationDoseDefaultsVersionToZeroForOptimisticLocking() {
        assertEquals(0L, new VaccinationDose().getVersion());
    }
}

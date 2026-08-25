package com.medicare.backend.features.growth.service;

import com.medicare.backend.features.auth.enums.Gender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertNull;

class WhoGrowthCalculatorServiceTest {

    private WhoGrowthCalculatorService service;
    private WhoGrowthCalculatorService.LmsParameter male;
    private WhoGrowthCalculatorService.LmsParameter female;

    @BeforeEach
    void setUp() throws Exception {
        service = new WhoGrowthCalculatorService();
        male = new WhoGrowthCalculatorService.LmsParameter(1, 1.0, 10.0, 0.1);
        female = new WhoGrowthCalculatorService.LmsParameter(1, 1.0, 20.0, 0.1);

        setField("wfaMale", Map.of(1, male));
        setField("wfaFemale", Map.of(1, female));
        setField("lhfaMale", Map.of(1, male));
        setField("lhfaFemale", Map.of(1, female));
        setField("bmiMale5to19", Map.of(1, male));
        setField("bmiFemale5to19", Map.of(1, female));
    }

    @Test
    void selectsSexSpecificTableForSupportedGenders() {
        assertSame(male, service.getWfaParameter(1, Gender.MALE));
        assertSame(female, service.getWfaParameter(1, Gender.FEMALE));
        assertSame(male, service.getLhfaParameter(1, Gender.MALE));
        assertSame(female, service.getLhfaParameter(1, Gender.FEMALE));
        assertSame(male, service.getBmiParameter(1, Gender.MALE));
        assertSame(female, service.getBmiParameter(1, Gender.FEMALE));
    }

    @Test
    void doesNotApplySexSpecificTableToOtherOrMissingGender() {
        for (Gender unsupported : new Gender[]{Gender.OTHER, null}) {
            assertNull(service.getWfaParameter(1, unsupported));
            assertNull(service.getLhfaParameter(1, unsupported));
            assertNull(service.getBmiParameter(1, unsupported));
        }
    }

    private void setField(String fieldName, Object value) throws Exception {
        Field field = WhoGrowthCalculatorService.class.getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(service, value);
    }
}
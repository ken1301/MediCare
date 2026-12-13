package com.medicare.backend.features.medication.controller;

import com.medicare.backend.core.exception.GlobalExceptionHandler;
import com.medicare.backend.features.medication.dto.request.CreateMedicationRequest;
import com.medicare.backend.features.medication.dto.response.MedicationResponse;
import com.medicare.backend.features.medication.service.MedicationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class MedicationControllerValidationTest {

    private MockMvc mockMvc;

    @Mock
    private MedicationService medicationService;

    @BeforeEach
    void setUp() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(new MedicationController(medicationService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void createMedication_rejectsMissingRequiredFieldsBeforeServiceCall() throws Exception {
        mockMvc.perform(post("/health-profiles/7/medications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"medicineName":"","frequency":null,"startDate":null}
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(containsString("Dữ liệu không hợp lệ")));

        verifyNoInteractions(medicationService);
    }

    @Test
    void updateMedication_rejectsInvalidTimeSlotBeforeServiceCall() throws Exception {
        mockMvc.perform(put("/medications/7")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"timeSlots":["25:00"]}
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(containsString("Dữ liệu không hợp lệ")));

        verifyNoInteractions(medicationService);
    }

    @Test
    void createMedicationForwardsOptionalIdempotencyHeader() throws Exception {
        when(medicationService.createMedication(eq(7L), any(CreateMedicationRequest.class), eq("ocr-line-uuid")))
                .thenReturn(MedicationResponse.builder().id(44L).build());

        mockMvc.perform(post("/health-profiles/7/medications")
                        .header("X-Idempotency-Key", "ocr-line-uuid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"medicineName":"Fixture medication","frequency":"AS_NEEDED","startDate":"2026-12-13"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(44));

        verify(medicationService).createMedication(eq(7L), any(CreateMedicationRequest.class), eq("ocr-line-uuid"));
    }

    @Test
    void createMedicationStillAcceptsRequestsWithoutIdempotencyHeader() throws Exception {
        when(medicationService.createMedication(eq(7L), any(CreateMedicationRequest.class), isNull()))
                .thenReturn(MedicationResponse.builder().id(45L).build());

        mockMvc.perform(post("/health-profiles/7/medications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"medicineName":"Fixture medication","frequency":"AS_NEEDED","startDate":"2026-12-13"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(45));

        verify(medicationService).createMedication(eq(7L), any(CreateMedicationRequest.class), isNull());
    }
}

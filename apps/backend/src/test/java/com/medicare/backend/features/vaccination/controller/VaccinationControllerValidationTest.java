package com.medicare.backend.features.vaccination.controller;

import com.medicare.backend.core.exception.GlobalExceptionHandler;
import com.medicare.backend.features.vaccination.service.VaccinationService;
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
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class VaccinationControllerValidationTest {

    private MockMvc mockMvc;

    @Mock
    private VaccinationService vaccinationService;

    @BeforeEach
    void setUp() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(new VaccinationController(vaccinationService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void createVaccinationPlan_rejectsInvalidStatusBeforeServiceCall() throws Exception {
        mockMvc.perform(post("/health-profiles/42/vaccinations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vaccineName\":\"MMR\",\"doseNumber\":1,"
                                + "\"status\":\"UNKNOWN\",\"date\":\"2026-10-01\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(containsString("Dữ liệu không hợp lệ")));

        verifyNoInteractions(vaccinationService);
    }

    @Test
    void updateScheduledDose_rejectsMissingDateBeforeServiceCall() throws Exception {
        mockMvc.perform(put("/vaccination-doses/42")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"location\":\"Clinic\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(containsString("Dữ liệu không hợp lệ")));

        verifyNoInteractions(vaccinationService);
    }

    @Test
    void administerDose_rejectsFutureDateBeforeServiceCall() throws Exception {
        mockMvc.perform(put("/vaccination-doses/42/administer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dateAdministered\":\"2099-01-01\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(containsString("Dữ liệu không hợp lệ")));

        verifyNoInteractions(vaccinationService);
    }
}

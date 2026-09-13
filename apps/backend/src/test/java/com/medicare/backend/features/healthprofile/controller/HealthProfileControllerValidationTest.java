package com.medicare.backend.features.healthprofile.controller;

import com.medicare.backend.core.exception.GlobalExceptionHandler;
import com.medicare.backend.features.healthprofile.service.HealthProfileService;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class HealthProfileControllerValidationTest {

    private MockMvc mockMvc;

    @Mock
    private HealthProfileService healthProfileService;

    @BeforeEach
    void setUp() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(new HealthProfileController(healthProfileService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void createDependentProfile_rejectsMissingRequiredFieldsBeforeServiceCall() throws Exception {
        mockMvc.perform(post("/profiles/dependents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"familyId\":0,\"fullName\":\"\",\"relationship\":\"\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(containsString("Dữ liệu không hợp lệ")));

        verifyNoInteractions(healthProfileService);
    }

    @Test
    void createHealthProfile_rejectsFutureDateOfBirthBeforeServiceCall() throws Exception {
        mockMvc.perform(post("/health-profiles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Patient\",\"dateOfBirth\":\"2099-01-01\","
                                + "\"gender\":\"MALE\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(containsString("Dữ liệu không hợp lệ")));

        verifyNoInteractions(healthProfileService);
    }

    @Test
    void updateMedicalInfo_rejectsInvalidEmergencyPhoneBeforeServiceCall() throws Exception {
        mockMvc.perform(put("/health-profiles/42/medical-info")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"emergencyContactPhone\":\"not-a-phone\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(containsString("Dữ liệu không hợp lệ")));

        verifyNoInteractions(healthProfileService);
    }
}

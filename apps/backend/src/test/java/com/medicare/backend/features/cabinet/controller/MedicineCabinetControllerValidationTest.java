package com.medicare.backend.features.cabinet.controller;

import com.medicare.backend.core.exception.GlobalExceptionHandler;
import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.features.cabinet.service.MedicineCabinetService;
import com.medicare.backend.features.cabinet.dto.response.CabinetMedicineResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class MedicineCabinetControllerValidationTest {

    private MockMvc mockMvc;

    @Mock
    private MedicineCabinetService medicineCabinetService;

    @BeforeEach
    void setUp() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(new MedicineCabinetController(medicineCabinetService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver())
                .build();
    }

    @Test
    void createCabinet_rejectsMissingFamilyBeforeServiceCall() throws Exception {
        mockMvc.perform(post("/cabinets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Home cabinet\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(containsString("Dữ liệu không hợp lệ")));

        verifyNoInteractions(medicineCabinetService);
    }

    @Test
    void addMedicine_rejectsNegativeQuantityBeforeServiceCall() throws Exception {
        mockMvc.perform(post("/cabinets/7/medicines")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"medicineName\":\"Paracetamol\",\"quantity\":-1}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(containsString("Dữ liệu không hợp lệ")));

        verifyNoInteractions(medicineCabinetService);
    }

    @Test
    void updateMedicine_rejectsPastExpiryBeforeServiceCall() throws Exception {
        mockMvc.perform(put("/cabinets/7/medicines/9")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expiryDate\":\"2020-01-01\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(containsString("Dữ liệu không hợp lệ")));

        verifyNoInteractions(medicineCabinetService);
    }

    @Test
    void getMedicinesPage_bindsDefaultStatusWithoutParameterMetadata() throws Exception {
        when(medicineCabinetService.getMedicinesPage(eq(7L), eq("all"), any()))
                .thenReturn(new PageResponse<>(java.util.List.<CabinetMedicineResponse>of(), 0, 50, 0, 0, true));

        mockMvc.perform(get("/cabinets/7/medicines/v2"))
                .andExpect(status().isOk());

        verify(medicineCabinetService).getMedicinesPage(eq(7L), eq("all"), any());
    }
}

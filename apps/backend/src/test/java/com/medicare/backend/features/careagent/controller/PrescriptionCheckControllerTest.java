package com.medicare.backend.features.careagent.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.medicare.backend.core.exception.GlobalExceptionHandler;
import com.medicare.backend.features.careagent.CareAgentFeature;
import com.medicare.backend.features.careagent.check.CheckFinding;
import com.medicare.backend.features.careagent.check.CheckFindingCode;
import com.medicare.backend.features.careagent.check.CheckItem;
import com.medicare.backend.features.careagent.check.PrescriptionCheckResult;
import com.medicare.backend.features.careagent.check.PrescriptionCheckService;
import com.medicare.backend.features.healthprofile.controller.DrugAllergyController;
import com.medicare.backend.features.healthprofile.enums.DrugAllergyStatus;
import com.medicare.backend.features.healthprofile.service.DrugAllergyService;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class PrescriptionCheckControllerTest {

    private static final String URL = "/health-profiles/7/prescription-checks";

    @Mock
    private PrescriptionCheckService checks;
    @Mock
    private DrugAllergyService drugAllergies;

    @Test
    void returnsFindingsPerMedicine() throws Exception {
        when(checks.check(7L, List.of("Augmentin"))).thenReturn(new PrescriptionCheckResult(
                List.of(new CheckItem(0, "Augmentin", List.of(new CheckFinding(
                        CheckFindingCode.ALLERGY_MATCH, "amoxicillin", "Nhóm penicillin", List.of())))),
                DrugAllergyStatus.DECLARED, null, List.of(), "hash"));

        send(true, List.of("Augmentin"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].findings[0].code").value("ALLERGY_MATCH"))
                .andExpect(jsonPath("$.data.items[0].findings[0].allergyLabel").value("Nhóm penicillin"))
                .andExpect(jsonPath("$.data.checkHash").value("hash"));
    }

    @Test
    void rejectsEmptyOversizedAndBlankNames() throws Exception {
        send(true, List.of()).andExpect(status().isUnprocessableEntity());
        send(true, Collections.nCopies(31, "Hapacol")).andExpect(status().isUnprocessableEntity());
        send(true, List.of(" ")).andExpect(status().isUnprocessableEntity());
        send(true, List.of("a".repeat(201))).andExpect(status().isUnprocessableEntity());
        verifyNoInteractions(checks);
    }

    @Test
    void viewOnlyCaregiverIsRefused() throws Exception {
        when(checks.check(eq(7L), any())).thenThrow(new AccessDeniedException("view only"));

        send(true, List.of("Hapacol")).andExpect(status().isForbidden());
    }

    @Test
    void everyEndpointIsHiddenWhileTheFeatureIsOff() throws Exception {
        send(false, List.of("Hapacol")).andExpect(status().isNotFound());
        mvc(false).perform(get("/health-profiles/7/drug-allergies")).andExpect(status().isNotFound());
        mvc(false).perform(put("/health-profiles/7/drug-allergies")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"NONE\"}"))
                .andExpect(status().isNotFound());
        verifyNoInteractions(checks, drugAllergies);
    }

    private ResultActions send(boolean enabled, List<String> names) throws Exception {
        return mvc(enabled).perform(post(URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(new ObjectMapper().writeValueAsString(Map.of("medicineNames", names))));
    }

    private MockMvc mvc(boolean enabled) {
        CareAgentFeature feature = new CareAgentFeature(enabled);
        return MockMvcBuilders.standaloneSetup(
                        new PrescriptionCheckController(feature, checks),
                        new DrugAllergyController(feature, drugAllergies))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }
}

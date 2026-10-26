package com.medicare.backend.features.doctorverification.controller;

import com.medicare.backend.core.exception.GlobalExceptionHandler;
import com.medicare.backend.features.doctorverification.dto.request.ApproveDoctorVerificationRequest;
import com.medicare.backend.features.doctorverification.service.DoctorVerificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class DoctorVerificationControllerValidationTest {

    private MockMvc mockMvc;

    @Mock
    private DoctorVerificationService doctorVerificationService;

    @BeforeEach
    void setUp() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new DoctorVerificationController(doctorVerificationService),
                        new AdminVerificationController(doctorVerificationService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void submitRequest_rejectsMissingRequiredFieldsBeforeServiceCall() throws Exception {
        mockMvc.perform(post("/doctor-verifications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"certificationNumber\":\"\",\"specialty\":\"\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(containsString("Dữ liệu không hợp lệ")));

        verifyNoInteractions(doctorVerificationService);
    }

    @Test
    void submitRequest_rejectsNonHttpDocumentUrlBeforeServiceCall() throws Exception {
        mockMvc.perform(post("/doctor-verifications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"certificationNumber\":\"CERT-42\",\"specialty\":\"Pediatrics\","
                                + "\"hospitalName\":\"City Clinic\",\"documentUrl\":\"javascript:alert(1)\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(containsString("Dữ liệu không hợp lệ")));

        verifyNoInteractions(doctorVerificationService);
    }

    @Test
    void rejectRequest_rejectsBlankReasonBeforeServiceCall() throws Exception {
        mockMvc.perform(patch("/admin/doctor-verifications/42/reject")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rejectionReason\":\"   \"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(containsString("Dữ liệu không hợp lệ")));

        verifyNoInteractions(doctorVerificationService);
    }

    @Test
    void approveRequest_rejectsMissingScopeOrNotesBeforeServiceCall() throws Exception {
        mockMvc.perform(patch("/admin/doctor-verifications/42/approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"verifiedScope\":\"  \",\"reviewNotes\":\"\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(containsString("Dữ liệu không hợp lệ")));

        verifyNoInteractions(doctorVerificationService);
    }

    @Test
    void approveRequest_acceptsOptionalLocalDateAndPassesReviewBody() throws Exception {
        mockMvc.perform(patch("/admin/doctor-verifications/42/approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"verifiedScope\":\"Free text scope\","
                                + "\"reviewNotes\":\"Reviewed uploaded document\","
                                + "\"credentialValidUntil\":\"2030-05-31\"}"))
                .andExpect(status().isOk());

        org.mockito.ArgumentCaptor<ApproveDoctorVerificationRequest> requestCaptor =
                org.mockito.ArgumentCaptor.forClass(ApproveDoctorVerificationRequest.class);
        verify(doctorVerificationService).approveRequest(org.mockito.ArgumentMatchers.eq(42L), requestCaptor.capture());
        org.junit.jupiter.api.Assertions.assertEquals("Free text scope", requestCaptor.getValue().getVerifiedScope());
        org.junit.jupiter.api.Assertions.assertEquals("Reviewed uploaded document", requestCaptor.getValue().getReviewNotes());
        org.junit.jupiter.api.Assertions.assertEquals(
                java.time.LocalDate.of(2030, 5, 31), requestCaptor.getValue().getCredentialValidUntil());
    }

    @Test
    void selfSubmitEndpointIsRestrictedToUserRole() throws Exception {
        PreAuthorize authorization = DoctorVerificationController.class
                .getMethod("submitRequest", com.medicare.backend.features.doctorverification.dto.request.SubmitDoctorVerificationRequest.class)
                .getAnnotation(PreAuthorize.class);

        org.junit.jupiter.api.Assertions.assertNotNull(authorization);
        org.junit.jupiter.api.Assertions.assertEquals("hasRole('USER')", authorization.value());
    }
}

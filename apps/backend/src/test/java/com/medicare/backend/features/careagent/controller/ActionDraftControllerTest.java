package com.medicare.backend.features.careagent.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.medicare.backend.core.exception.GlobalExceptionHandler;
import com.medicare.backend.features.careagent.CareAgentFeature;
import com.medicare.backend.features.careagent.draft.ActionDraftConfirmService;
import com.medicare.backend.features.careagent.draft.ActionDraftService;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class ActionDraftControllerTest {

    private static final String MEDICINE = """
            {"type":"MEDICATION_BATCH","medications":[{"medicineName":"%s","frequency":"ONCE_DAILY",
            "timesPerDay":1,"timeSlots":["08:00"],"startDate":"2026-12-29"}]}""";

    private final ActionDraftService drafts = mock(ActionDraftService.class);
    private final ActionDraftConfirmService confirmations = mock(ActionDraftConfirmService.class);

    @Test
    void validatesEachMedicineBeforeStoringADraft() throws Exception {
        mvc(true).perform(json(post("/health-profiles/7/action-drafts"), MEDICINE.formatted("Hapacol")))
                .andExpect(status().isOk());
        verify(drafts).create(eq(7L), isNull(), any());

        mvc(true).perform(json(post("/health-profiles/8/action-drafts"), MEDICINE.formatted(" ")))
                .andExpect(status().isUnprocessableEntity());
        mvc(true).perform(json(post("/action-drafts/1/confirm"), "{\"booking\":{\"message\":\"x\"}}"))
                .andExpect(status().isUnprocessableEntity());
        verifyNoInteractions(confirmations);
    }

    @Test
    void everyEndpointIsHiddenWhileTheFeatureIsOff() throws Exception {
        for (MockHttpServletRequestBuilder request : new MockHttpServletRequestBuilder[] {
                json(post("/health-profiles/7/action-drafts"), MEDICINE.formatted("Hapacol")),
                get("/action-drafts/1"),
                post("/action-drafts/1/cancel"),
                json(post("/action-drafts/1/confirm"), "{}")}) {
            mvc(false).perform(request).andExpect(status().isNotFound());
        }
        verifyNoInteractions(drafts, confirmations);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private MockMvc mvc(boolean enabled) {
        return MockMvcBuilders.standaloneSetup(
                        new ActionDraftController(new CareAgentFeature(enabled), drafts, confirmations))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }
}

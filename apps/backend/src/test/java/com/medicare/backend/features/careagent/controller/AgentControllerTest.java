package com.medicare.backend.features.careagent.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.medicare.backend.core.exception.GlobalExceptionHandler;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.aichat.exception.AiChatContextMismatchException;
import com.medicare.backend.features.aichat.service.AiChatReadiness;
import com.medicare.backend.features.careagent.CareAgentFeature;
import com.medicare.backend.features.careagent.agent.AgentService;
import com.medicare.backend.features.careagent.dto.AgentRunResponse;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class AgentControllerTest {

    private static final String BODY = "{\"message\":\"Hôm nay uống gì?\",\"profileId\":7}";

    private final AgentService service = mock(AgentService.class);
    private final AiChatReadiness readiness = mock(AiChatReadiness.class);

    @BeforeEach
    void ready() {
        when(readiness.isReady()).thenReturn(true);
    }

    @Test
    void acceptsAMessageAndReportsTheRun() throws Exception {
        when(service.send(any(), anyString())).thenReturn(new AgentRunResponse(
                5L, 6L, "RUNNING", "THINKING", null, List.of(), false, false, false, List.of(), null));

        mvc(true).perform(send(BODY).header("X-Idempotency-Key", "k"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.runId").value(5))
                .andExpect(jsonPath("$.data.stage").value("THINKING"));
    }

    @Test
    void everyEndpointIsHiddenWhileASwitchIsOff() throws Exception {
        for (boolean feature : new boolean[] {false, true}) {
            when(readiness.isReady()).thenReturn(!feature);
            for (MockHttpServletRequestBuilder request : new MockHttpServletRequestBuilder[] {
                    send(BODY).header("X-Idempotency-Key", "k"),
                    get("/agent/runs/5"),
                    post("/agent/runs/5/cancel")}) {
                mvc(feature).perform(request).andExpect(status().isNotFound());
            }
        }
        verifyNoInteractions(service);
    }

    @Test
    void refusesIncompleteRequests() throws Exception {
        mvc(true).perform(send(BODY)).andExpect(status().isBadRequest());
        mvc(true).perform(send("{\"message\":\" \",\"profileId\":7}").header("X-Idempotency-Key", "k"))
                .andExpect(status().isUnprocessableEntity());
        mvc(true).perform(send("{\"message\":\"Chào\"}").header("X-Idempotency-Key", "k"))
                .andExpect(status().isUnprocessableEntity());
        verifyNoInteractions(service);
    }

    @Test
    void someoneElsesRunIsNotFoundAndAnEndedSessionIsAConflict() throws Exception {
        when(service.get(5L)).thenThrow(new ResourceNotFoundException("AgentRun", "id", "5"));
        when(service.get(6L)).thenThrow(new AiChatContextMismatchException());

        mvc(true).perform(get("/agent/runs/5")).andExpect(status().isNotFound());
        mvc(true).perform(get("/agent/runs/6")).andExpect(status().isConflict());
    }

    @Test
    void onlyUsersMayTalkToTheAgent() {
        assertThat(AgentController.class.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasRole('USER')");
    }

    private static MockHttpServletRequestBuilder send(String body) {
        return post("/agent/messages").contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private MockMvc mvc(boolean enabled) {
        return MockMvcBuilders.standaloneSetup(
                        new AgentController(new CareAgentFeature(enabled), readiness, service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }
}

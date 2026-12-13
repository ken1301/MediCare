package com.medicare.backend.features.booking.controller;

import com.medicare.backend.core.exception.GlobalExceptionHandler;
import com.medicare.backend.features.booking.service.BookingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class BookingRescheduleControllerValidationTest {

    private MockMvc mockMvc;

    @Mock
    private BookingService bookingService;

    @BeforeEach
    void setUp() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(new BookingController(bookingService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void rescheduleRequestRejectsMissingScheduledAtBeforeServiceCall() throws Exception {
        mockMvc.perform(post("/bookings/42/reschedule-request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnprocessableEntity());

        verifyNoInteractions(bookingService);
    }

    @Test
    void rescheduleRequestRejectsPastInstantBeforeServiceCall() throws Exception {
        mockMvc.perform(post("/bookings/42/reschedule-request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scheduledAt\":\"2000-01-01T00:00:00Z\"}"))
                .andExpect(status().isUnprocessableEntity());

        verifyNoInteractions(bookingService);
    }

    @Test
    void rescheduleDeclineRejectsBlankReasonBeforeServiceCall() throws Exception {
        mockMvc.perform(post("/bookings/42/reschedule-decline")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"   \"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false));

        verifyNoInteractions(bookingService);
    }

    @Test
    void rescheduleDeclineRejectsOversizedReasonBeforeServiceCall() throws Exception {
        String reason = "x".repeat(2001);
        mockMvc.perform(post("/bookings/42/reschedule-decline")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"%s\"}".formatted(reason)))
                .andExpect(status().isUnprocessableEntity());

        verifyNoInteractions(bookingService);
    }
}

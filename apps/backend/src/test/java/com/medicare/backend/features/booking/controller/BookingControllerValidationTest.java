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

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class BookingControllerValidationTest {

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
    void cancelBooking_rejectsOversizedReasonBeforeServiceCall() throws Exception {
        String oversizedReason = "x".repeat(2001);

        mockMvc.perform(post("/bookings/42/cancel")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cancellationReason":"%s"}
                                """.formatted(oversizedReason)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(containsString("Dữ liệu không hợp lệ")));

        verifyNoInteractions(bookingService);
    }

    @Test
    void createBooking_rejectsMissingRequiredFieldsBeforeServiceCall() throws Exception {
        mockMvc.perform(post("/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"Need a consultation\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(containsString("Dữ liệu không hợp lệ")));

        verifyNoInteractions(bookingService);
    }

    @Test
    void createBooking_rejectsNonPositiveHealthProfileBeforeServiceCall() throws Exception {
        mockMvc.perform(post("/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"doctorId\":7,\"healthProfileId\":0,"
                                + "\"requestType\":\"ONLINE_CHAT\",\"note\":\"Need a consultation\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(containsString("Dữ liệu không hợp lệ")));

        verifyNoInteractions(bookingService);
    }

    @Test
    void rejectBooking_rejectsBlankReasonBeforeServiceCall() throws Exception {
        mockMvc.perform(post("/bookings/42/reject")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rejectionReason\":\"   \"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(containsString("Dữ liệu không hợp lệ")));

        verifyNoInteractions(bookingService);
    }

    @Test
    void cancelBooking_withoutBody_preservesOptionalCancellationContract() throws Exception {
        mockMvc.perform(post("/bookings/42/cancel"))
                .andExpect(status().isOk());

        verify(bookingService).cancelBooking(org.mockito.ArgumentMatchers.eq(42L),
                org.mockito.ArgumentMatchers.argThat(request ->
                        request != null && request.getCancellationReason() == null));
    }
    @Test
    void confirmSchedule_rejectsPastScheduledAtBeforeServiceCall() throws Exception {
        mockMvc.perform(post("/bookings/42/confirm-schedule")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"scheduledAt":"2000-01-01T00:00:00Z"}
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(containsString("Dữ liệu không hợp lệ")));

        verifyNoInteractions(bookingService);
    }

    @Test
    void confirmSchedule_rejectsOversizedLocationBeforeServiceCall() throws Exception {
        String oversizedLocation = "x".repeat(301);

        mockMvc.perform(post("/bookings/42/confirm-schedule")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"scheduledAt":"2099-01-01T00:00:00Z","confirmedLocation":"%s"}
                                """.formatted(oversizedLocation)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(containsString("Dữ liệu không hợp lệ")));

        verifyNoInteractions(bookingService);
    }

    @Test
    void confirmSchedule_rejectsOversizedNoteBeforeServiceCall() throws Exception {
        String oversizedNote = "x".repeat(2001);

        mockMvc.perform(post("/bookings/42/confirm-schedule")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"scheduledAt":"2099-01-01T00:00:00Z","confirmedNote":"%s"}
                                """.formatted(oversizedNote)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(containsString("Dữ liệu không hợp lệ")));

        verifyNoInteractions(bookingService);
    }
}

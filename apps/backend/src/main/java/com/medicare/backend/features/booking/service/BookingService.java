package com.medicare.backend.features.booking.service;

import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.features.booking.dto.request.CancelBookingRequest;
import com.medicare.backend.features.booking.dto.request.ConfirmBookingScheduleRequest;
import com.medicare.backend.features.booking.dto.request.CreateBookingRequest;
import com.medicare.backend.features.booking.dto.request.RejectBookingRequest;
import com.medicare.backend.features.booking.dto.request.RescheduleBookingRequest;
import com.medicare.backend.features.booking.dto.request.DeclineRescheduleRequest;
import com.medicare.backend.features.booking.dto.response.BookingResponse;
import com.medicare.backend.features.booking.dto.response.DoctorBookingCapacityResponse;
import com.medicare.backend.features.booking.dto.response.ConsultationThreadInboxResponse;
import com.medicare.backend.features.booking.dto.response.ConsultationThreadResponse;
import com.medicare.backend.features.doctorverification.dto.response.DoctorSummaryResponse;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.time.LocalDate;

public interface BookingService {
    List<DoctorSummaryResponse> getAvailableDoctors();
    PageResponse<DoctorSummaryResponse> getAvailableDoctorsPage(Pageable pageable);
    DoctorBookingCapacityResponse getDoctorCapacity(Long doctorId, LocalDate date);
    BookingResponse createBookingRequest(CreateBookingRequest request);
    List<BookingResponse> getDoctorBookings();
    PageResponse<BookingResponse> getDoctorBookingsPage(Pageable pageable);
    List<BookingResponse> getPatientBookings();
    PageResponse<BookingResponse> getPatientBookingsPage(Pageable pageable);
    List<ConsultationThreadInboxResponse> getConsultationInbox();
    PageResponse<ConsultationThreadInboxResponse> getConsultationInboxPage(Pageable pageable);
    BookingResponse approveBooking(Long id);
    BookingResponse confirmSchedule(Long bookingId, ConfirmBookingScheduleRequest request);
    BookingResponse requestReschedule(Long bookingId, RescheduleBookingRequest request);
    BookingResponse declineReschedule(Long bookingId, DeclineRescheduleRequest request);
    BookingResponse rejectBooking(Long id, RejectBookingRequest request);
    BookingResponse cancelBooking(Long bookingId, CancelBookingRequest request);
    BookingResponse completeConsultation(Long id);
    BookingResponse restrictMessaging(Long id);
    BookingResponse unrestrictMessaging(Long id);
    ConsultationThreadResponse provisionConsultationThread(Long bookingId);
}

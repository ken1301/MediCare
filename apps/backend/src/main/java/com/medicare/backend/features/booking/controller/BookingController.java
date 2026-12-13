package com.medicare.backend.features.booking.controller;

import com.medicare.backend.core.api.ApiResponse;
import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.features.booking.dto.request.CancelBookingRequest;
import com.medicare.backend.features.booking.dto.request.ConfirmBookingScheduleRequest;
import com.medicare.backend.features.booking.dto.request.CreateBookingRequest;
import com.medicare.backend.features.booking.dto.request.RejectBookingRequest;
import com.medicare.backend.features.booking.dto.request.RescheduleBookingRequest;
import com.medicare.backend.features.booking.dto.request.DeclineRescheduleRequest;
import com.medicare.backend.features.booking.dto.response.BookingResponse;
import com.medicare.backend.features.booking.dto.response.ConsultationThreadInboxResponse;
import com.medicare.backend.features.booking.dto.response.ConsultationThreadResponse;
import com.medicare.backend.features.booking.service.BookingService;
import com.medicare.backend.features.doctorverification.dto.response.DoctorSummaryResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;

import java.util.List;
import java.time.LocalDate;

@RestController
@RequestMapping("/bookings")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('USER', 'DOCTOR', 'ADMIN')")
public class BookingController {

    private final BookingService bookingService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<BookingResponse> createBookingRequest(@Valid @RequestBody CreateBookingRequest request) {
        BookingResponse response = bookingService.createBookingRequest(request);
        return ApiResponse.success("Yêu cầu đã được gửi. Đang chờ bác sĩ xác nhận.", response);
    }

    @GetMapping("/doctors")
    public ApiResponse<List<DoctorSummaryResponse>> getAvailableDoctors() {
        return ApiResponse.success("Danh sách bác sĩ khả dụng", bookingService.getAvailableDoctors());
    }

    @GetMapping("/doctors/v2")
    public ApiResponse<PageResponse<DoctorSummaryResponse>> getAvailableDoctorsPage(
            @PageableDefault(size = 30, sort = {"updatedAt", "id"}, direction = Sort.Direction.DESC)
            Pageable pageable) {
        return ApiResponse.success("Danh sách bác sĩ khả dụng",
                bookingService.getAvailableDoctorsPage(pageable));
    }

    @GetMapping("/doctors/{doctorId}/capacity")
    public ApiResponse<com.medicare.backend.features.booking.dto.response.DoctorBookingCapacityResponse> getDoctorCapacity(
            @PathVariable("doctorId") Long doctorId,
            @RequestParam("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResponse.success("Sức chứa lịch khám theo ca",
                bookingService.getDoctorCapacity(doctorId, date));
    }

    @GetMapping("/doctor")
    @PreAuthorize("hasRole('DOCTOR')")
    public ApiResponse<List<BookingResponse>> getDoctorBookings() {
        return ApiResponse.success("Lấy danh sách yêu cầu khám thành công", bookingService.getDoctorBookings());
    }

    @GetMapping("/doctor/v2")
    @PreAuthorize("hasRole('DOCTOR')")
    public ApiResponse<PageResponse<BookingResponse>> getDoctorBookingsPage(
            @PageableDefault(size = 30, sort = {"createdAt", "id"}, direction = Sort.Direction.DESC)
            Pageable pageable) {
        return ApiResponse.success("Lấy danh sách yêu cầu khám thành công",
                bookingService.getDoctorBookingsPage(pageable));
    }

    @GetMapping("/patient")
    @PreAuthorize("hasAnyRole('USER', 'DOCTOR')")
    public ApiResponse<List<BookingResponse>> getPatientBookings() {
        return ApiResponse.success("Lấy lịch sử đặt khám thành công", bookingService.getPatientBookings());
    }

    @GetMapping("/patient/v2")
    @PreAuthorize("hasAnyRole('USER', 'DOCTOR')")
    public ApiResponse<PageResponse<BookingResponse>> getPatientBookingsPage(
            @PageableDefault(size = 30, sort = {"createdAt", "id"}, direction = Sort.Direction.DESC)
            Pageable pageable) {
        return ApiResponse.success("Lấy lịch sử đặt khám thành công",
                bookingService.getPatientBookingsPage(pageable));
    }

    @GetMapping("/consultation-inbox")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<ConsultationThreadInboxResponse>> getConsultationInbox() {
        return ApiResponse.success("Lấy danh sách tin nhắn tư vấn thành công", bookingService.getConsultationInbox());
    }

    @GetMapping("/consultation-inbox/v2")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<PageResponse<ConsultationThreadInboxResponse>> getConsultationInboxPage(
            @PageableDefault(size = 30, sort = "id", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return ApiResponse.success("Lấy danh sách tin nhắn tư vấn thành công",
                bookingService.getConsultationInboxPage(pageable));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasRole('DOCTOR')")
    public ApiResponse<BookingResponse> approveBooking(@PathVariable("id") Long id) {
        return ApiResponse.success("Đã chấp nhận yêu cầu khám", bookingService.approveBooking(id));
    }

    @PostMapping("/{id}/confirm-schedule")
    @PreAuthorize("hasRole('DOCTOR')")
    public ApiResponse<BookingResponse> confirmSchedule(
            @PathVariable("id") Long bookingId,
            @Valid @RequestBody ConfirmBookingScheduleRequest request) {
        return ApiResponse.success("Đã xác nhận lịch hẹn", bookingService.confirmSchedule(bookingId, request));
    }

    @PostMapping("/{id}/reschedule-request")
    @PreAuthorize("hasAnyRole('USER', 'DOCTOR')")
    public ApiResponse<BookingResponse> requestReschedule(
            @PathVariable("id") Long bookingId,
            @Valid @RequestBody RescheduleBookingRequest request) {
        return ApiResponse.success("Đã gửi đề nghị đổi lịch", bookingService.requestReschedule(bookingId, request));
    }

    @PostMapping("/{id}/reschedule-decline")
    @PreAuthorize("hasRole('DOCTOR')")
    public ApiResponse<BookingResponse> declineReschedule(
            @PathVariable("id") Long bookingId,
            @Valid @RequestBody DeclineRescheduleRequest request) {
        return ApiResponse.success("Đã từ chối đề nghị đổi lịch", bookingService.declineReschedule(bookingId, request));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasRole('DOCTOR')")
    public ApiResponse<BookingResponse> rejectBooking(
            @PathVariable("id") Long bookingId,
            @Valid @RequestBody RejectBookingRequest request) {
        return ApiResponse.success("Đã từ chối yêu cầu khám", bookingService.rejectBooking(bookingId, request));
    }

    @PostMapping("/{id}/cancel")
    public ApiResponse<BookingResponse> cancelBooking(
            @PathVariable("id") Long bookingId,
            @Valid @RequestBody(required = false) CancelBookingRequest request) {
        CancelBookingRequest payload = request != null ? request : new CancelBookingRequest();
        return ApiResponse.success("Đã hủy yêu cầu đặt lịch", bookingService.cancelBooking(bookingId, payload));
    }

    @PostMapping("/{id}/complete")
    @PreAuthorize("hasRole('DOCTOR')")
    public ApiResponse<BookingResponse> completeConsultation(@PathVariable("id") Long id) {
        return ApiResponse.success("Phiên tư vấn đã kết thúc", bookingService.completeConsultation(id));
    }

    @PostMapping("/{id}/restrict")
    @PreAuthorize("hasRole('DOCTOR')")
    public ApiResponse<BookingResponse> restrictMessaging(@PathVariable("id") Long id) {
        return ApiResponse.success("Đã hạn chế nhắn tin", bookingService.restrictMessaging(id));
    }

    @PostMapping("/{id}/consultation-thread")
    public ApiResponse<ConsultationThreadResponse> provisionConsultationThread(@PathVariable("id") Long id) {
        return ApiResponse.success("Đã lấy thông tin luồng tư vấn", bookingService.provisionConsultationThread(id));
    }

    @PostMapping("/{id}/unrestrict")
    @PreAuthorize("hasRole('DOCTOR')")
    public ApiResponse<BookingResponse> unrestrictMessaging(@PathVariable("id") Long id) {
        return ApiResponse.success("Đã hủy hạn chế nhắn tin", bookingService.unrestrictMessaging(id));
    }
}

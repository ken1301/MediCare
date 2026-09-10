package com.medicare.backend.features.appointment.controller;

import com.medicare.backend.core.api.ApiResponse;
import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.features.appointment.dto.request.AppointmentCreateRequest;
import com.medicare.backend.features.appointment.dto.request.AppointmentMemberRequest;
import com.medicare.backend.features.appointment.dto.request.AppointmentNotesRequest;
import com.medicare.backend.features.appointment.dto.request.AppointmentUpdateRequest;
import com.medicare.backend.features.appointment.dto.response.AppointmentResponse;
import com.medicare.backend.features.appointment.service.AppointmentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;

import java.util.List;

@RestController
@RequestMapping("")
@RequiredArgsConstructor
@org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('USER', 'DOCTOR', 'ADMIN')")
public class AppointmentController {

    private final AppointmentService appointmentService;

    @PostMapping("/appointments")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AppointmentResponse> createAppointment(@Valid @RequestBody AppointmentCreateRequest request) {
        AppointmentResponse response = appointmentService.createAppointment(request);
        return ApiResponse.success("Tạo lịch khám thành công", response);
    }

    @GetMapping("/health-profiles/{id}/appointments")
    public ApiResponse<List<AppointmentResponse>> getProfileAppointments(@PathVariable("id") Long id) {
        List<AppointmentResponse> responses = appointmentService.getProfileAppointments(id);
        return ApiResponse.success("Lấy danh sách lịch khám của hồ sơ thành công", responses);
    }

    @GetMapping("/health-profiles/{id}/appointments/v2")
    public ApiResponse<PageResponse<AppointmentResponse>> getProfileAppointmentsPage(
            @PathVariable("id") Long id,
            @PageableDefault(size = 50, sort = {"appointmentDate", "id"}, direction = Sort.Direction.DESC)
            Pageable pageable) {
        return ApiResponse.success(appointmentService.getProfileAppointmentsPage(id, pageable));
    }

    @GetMapping("/appointments/upcoming")
    public ApiResponse<List<AppointmentResponse>> getUpcomingAppointments(@RequestParam("profileId") Long profileId) {
        List<AppointmentResponse> responses = appointmentService.getUpcomingAppointments(profileId);
        return ApiResponse.success("Lấy danh sách lịch khám sắp tới thành công", responses);
    }

    @GetMapping("/appointments/upcoming/v2")
    public ApiResponse<PageResponse<AppointmentResponse>> getUpcomingAppointmentsPage(
            @RequestParam("profileId") Long profileId,
            @PageableDefault(size = 50, sort = {"appointmentDate", "id"}, direction = Sort.Direction.ASC)
            Pageable pageable) {
        return ApiResponse.success(appointmentService.getUpcomingAppointmentsPage(profileId, pageable));
    }

    @PutMapping("/appointments/{id}")
    public ApiResponse<AppointmentResponse> updateAppointment(
            @PathVariable("id") Long id,
            @Valid @RequestBody AppointmentUpdateRequest request) {
        AppointmentResponse response = appointmentService.updateAppointment(id, request);
        return ApiResponse.success("Cập nhật lịch khám thành công", response);
    }

    @PutMapping("/appointments/{id}/cancel")
    public ApiResponse<AppointmentResponse> cancelAppointment(@PathVariable("id") Long id) {
        AppointmentResponse response = appointmentService.cancelAppointment(id);
        return ApiResponse.success("Đã hủy lịch khám", response);
    }

    @PutMapping("/appointments/{id}/complete")
    public ApiResponse<AppointmentResponse> completeAppointment(@PathVariable("id") Long id) {
        AppointmentResponse response = appointmentService.completeAppointment(id);
        return ApiResponse.success("Đã hoàn tất lịch khám", response);
    }

    @PostMapping("/appointments/{id}/members")
    public ApiResponse<AppointmentResponse> assignMember(
            @PathVariable("id") Long id,
            @Valid @RequestBody AppointmentMemberRequest request) {
        AppointmentResponse response = appointmentService.assignMember(id, request);
        return ApiResponse.success("Đã gán thành viên vào lịch khám", response);
    }

    @GetMapping("/appointments/{id}/notes")
    public ApiResponse<String> getNotes(@PathVariable("id") Long id) {
        String notes = appointmentService.getNotes(id);
        return ApiResponse.success("Lấy ghi chú kết quả khám thành công", notes);
    }

    @PutMapping("/appointments/{id}/notes")
    public ApiResponse<AppointmentResponse> updateNotes(
            @PathVariable("id") Long id,
            @Valid @RequestBody AppointmentNotesRequest request) {
        AppointmentResponse response = appointmentService.updateNotes(id, request);
        return ApiResponse.success("Cập nhật ghi chú kết quả khám thành công", response);
    }
}

package com.medicare.backend.features.appointment.service;

import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.features.appointment.dto.request.AppointmentCreateRequest;
import com.medicare.backend.features.appointment.dto.request.AppointmentMemberRequest;
import com.medicare.backend.features.appointment.dto.request.AppointmentNotesRequest;
import com.medicare.backend.features.appointment.dto.request.AppointmentUpdateRequest;
import com.medicare.backend.features.appointment.dto.response.AppointmentResponse;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface AppointmentService {
    AppointmentResponse createAppointment(AppointmentCreateRequest request);
    List<AppointmentResponse> getProfileAppointments(Long profileId);
    PageResponse<AppointmentResponse> getProfileAppointmentsPage(Long profileId, Pageable pageable);
    List<AppointmentResponse> getUpcomingAppointments(Long profileId);
    PageResponse<AppointmentResponse> getUpcomingAppointmentsPage(Long profileId, Pageable pageable);
    AppointmentResponse updateAppointment(Long id, AppointmentUpdateRequest request);
    AppointmentResponse cancelAppointment(Long id);
    AppointmentResponse completeAppointment(Long id);
    AppointmentResponse assignMember(Long id, AppointmentMemberRequest request);
    String getNotes(Long id);
    AppointmentResponse updateNotes(Long id, AppointmentNotesRequest request);
}

package com.medicare.backend.features.doctorverification.service;

import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.features.doctorverification.dto.request.ApproveDoctorVerificationRequest;
import com.medicare.backend.features.doctorverification.dto.request.RejectDoctorVerificationRequest;
import com.medicare.backend.features.doctorverification.dto.request.SubmitDoctorVerificationRequest;
import com.medicare.backend.features.doctorverification.dto.response.DoctorSummaryResponse;
import com.medicare.backend.features.doctorverification.dto.response.DoctorVerificationResponse;

import java.util.List;
import org.springframework.data.domain.Pageable;

public interface DoctorVerificationService {

    DoctorVerificationResponse submitRequest(SubmitDoctorVerificationRequest request);

    DoctorVerificationResponse getMyRequest();

    List<DoctorVerificationResponse> getPendingRequests();

    PageResponse<DoctorVerificationResponse> getPendingRequestsPage(Pageable pageable);

    DoctorVerificationResponse approveRequest(Long requestId, ApproveDoctorVerificationRequest request);

    DoctorVerificationResponse rejectRequest(Long requestId, RejectDoctorVerificationRequest request);

    List<DoctorSummaryResponse> getAllDoctors();

    PageResponse<DoctorSummaryResponse> getAllDoctorsPage(Pageable pageable);

    void revokeDoctorRights(Long userId);
}

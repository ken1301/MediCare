package com.medicare.backend.features.doctorverification.service;

import com.medicare.backend.features.doctorverification.dto.request.RejectDoctorVerificationRequest;
import com.medicare.backend.features.doctorverification.dto.request.SubmitDoctorVerificationRequest;
import com.medicare.backend.features.doctorverification.dto.response.DoctorSummaryResponse;
import com.medicare.backend.features.doctorverification.dto.response.DoctorVerificationResponse;

import java.util.List;

public interface DoctorVerificationService {

    DoctorVerificationResponse submitRequest(SubmitDoctorVerificationRequest request);

    DoctorVerificationResponse getMyRequest();

    List<DoctorVerificationResponse> getPendingRequests();

    DoctorVerificationResponse approveRequest(Long requestId);

    DoctorVerificationResponse rejectRequest(Long requestId, RejectDoctorVerificationRequest request);

    List<DoctorSummaryResponse> getAllDoctors();

    void revokeDoctorRights(Long userId);
}

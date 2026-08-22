package com.medicare.backend.features.doctor.service;

import com.medicare.backend.features.doctor.dto.DoctorPublicProfileResponse;

public interface DoctorProfileService {
    DoctorPublicProfileResponse getDoctorPublicProfile(Long doctorId);
}

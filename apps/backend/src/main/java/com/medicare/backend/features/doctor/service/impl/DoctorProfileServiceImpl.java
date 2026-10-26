package com.medicare.backend.features.doctor.service.impl;

import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.doctor.dto.DoctorPublicProfileResponse;
import com.medicare.backend.features.doctor.service.DoctorProfileService;
import com.medicare.backend.features.doctorverification.entity.DoctorVerification;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.medicare.backend.features.doctorverification.service.DoctorCredentialPolicy;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DoctorProfileServiceImpl implements DoctorProfileService {

    private final UserRepository userRepository;
    private final DoctorVerificationRepository doctorVerificationRepository;
    private final DoctorCredentialPolicy doctorCredentialPolicy;

    @Override
    @Transactional(readOnly = true)
    public DoctorPublicProfileResponse getDoctorPublicProfile(Long doctorId) {
        if (doctorId == null || doctorId <= 0) {
            throw new BadRequestException("Mã bác sĩ không hợp lệ");
        }
        User user = userRepository.findById(doctorId)
                .orElseThrow(() -> new ResourceNotFoundException("Bác sĩ không tồn tại"));

        if (user.getRole() != Role.DOCTOR || !user.getIsActive()) {
            throw new ResourceNotFoundException("Bác sĩ không tồn tại hoặc đã bị khóa");
        }

        DoctorVerification verification = doctorVerificationRepository.findByUserId(doctorId)
                .orElseThrow(() -> new ResourceNotFoundException("Bác sĩ chưa có hồ sơ được duyệt"));

        if (!doctorCredentialPolicy.isEligibleDoctor(user, verification)) {
            throw new ResourceNotFoundException("Hồ sơ bác sĩ chưa được duyệt");
        }

        String certificationNumber = verification.getCertificationNumber();
        String maskedCert = "****";
        if (certificationNumber != null && certificationNumber.length() > 4) {
            maskedCert = "****" + certificationNumber.substring(certificationNumber.length() - 4);
        }

        return DoctorPublicProfileResponse.builder()
                .id(user.getId())
                .fullName(user.getFullName())
                .avatarUrl(user.getAvatarUrl())
                .specialty(verification.getSpecialty())
                .hospitalName(verification.getHospitalName())
                .certificationNumber(maskedCert)
                .isVerified(true)
                .verifiedAt(verification.getUpdatedAt())
                .build();
    }
}

package com.medicare.backend.features.doctor;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.doctor.service.impl.DoctorProfileServiceImpl;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.medicare.backend.features.doctorverification.service.DoctorCredentialPolicy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class DoctorProfileServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private DoctorVerificationRepository doctorVerificationRepository;

    @Mock
    private DoctorCredentialPolicy doctorCredentialPolicy;

    @InjectMocks
    private DoctorProfileServiceImpl doctorProfileService;

    @Test
    void getDoctorPublicProfile_rejectsInvalidIdBeforeRepositoryLookup() {
        assertThrows(BadRequestException.class,
                () -> doctorProfileService.getDoctorPublicProfile(0L));

        verifyNoInteractions(userRepository, doctorVerificationRepository, doctorCredentialPolicy);
    }
}

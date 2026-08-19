package com.carenest.backend.features.growth.service.impl;

import com.carenest.backend.core.exception.BadRequestException;
import com.carenest.backend.features.family.repository.FamilyMemberRepository;
import com.carenest.backend.features.family.util.FamilySecurityUtil;
import com.carenest.backend.features.growth.dto.request.GrowthRecordCreateRequest;
import com.carenest.backend.features.growth.dto.response.GrowthRecordResponse;
import com.carenest.backend.features.growth.entity.GrowthRecord;
import com.carenest.backend.features.growth.mapper.GrowthMapper;
import com.carenest.backend.features.growth.repository.GrowthRecordRepository;
import com.carenest.backend.features.growth.service.WhoGrowthCalculatorService;
import com.carenest.backend.features.healthprofile.entity.HealthProfile;
import com.carenest.backend.features.healthprofile.repository.HealthProfileRepository;
import com.carenest.backend.features.notification.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import java.util.List;
import java.util.TimeZone;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GrowthRecordServiceImplTest {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @Mock
    private GrowthRecordRepository growthRecordRepository;
    @Mock
    private HealthProfileRepository healthProfileRepository;
    @Mock
    private GrowthMapper growthMapper;
    @Mock
    private WhoGrowthCalculatorService whoGrowthCalculatorService;
    @Mock
    private NotificationService notificationService;
    @Mock
    private FamilyMemberRepository familyMemberRepository;
    @Mock
    private FamilySecurityUtil familySecurityUtil;

    @InjectMocks
    private GrowthRecordServiceImpl growthRecordService;

    @Test
    void addRecord_rejectsFutureRecordDate() {
        HealthProfile profile = HealthProfile.builder()
                .dateOfBirth(LocalDate.of(2020, 1, 1))
                .build();
        GrowthRecordCreateRequest request = GrowthRecordCreateRequest.builder()
                .recordDate(LocalDate.now(BUSINESS_ZONE).plusDays(1))
                .build();

        when(healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(1L)).thenReturn(Optional.of(profile));

        assertThrows(BadRequestException.class, () -> growthRecordService.addRecord(1L, request));

        verifyNoInteractions(growthRecordRepository, growthMapper);
    }

    @Test
    void addRecord_acceptsVietnamBusinessTodayWhenJvmIsUtc() {
        HealthProfile profile = HealthProfile.builder()
                .dateOfBirth(LocalDate.of(2020, 1, 1))
                .build();
        LocalDate businessToday = LocalDate.now(BUSINESS_ZONE);
        GrowthRecordCreateRequest request = GrowthRecordCreateRequest.builder()
                .recordDate(businessToday)
                .weightKg(new java.math.BigDecimal("20.0"))
                .heightCm(new java.math.BigDecimal("110.0"))
                .build();
        GrowthRecord savedRecord = GrowthRecord.builder()
                .healthProfile(profile)
                .recordDate(businessToday)
                .weightKg(request.getWeightKg())
                .heightCm(request.getHeightCm())
                .build();

        when(healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(1L)).thenReturn(Optional.of(profile));
        when(growthRecordRepository.save(any(GrowthRecord.class))).thenReturn(savedRecord);
        when(growthMapper.toResponse(savedRecord)).thenReturn(GrowthRecordResponse.builder().build());

        TimeZone originalTimeZone = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
            assertDoesNotThrow(() -> growthRecordService.addRecord(1L, request));
        } finally {
            TimeZone.setDefault(originalTimeZone);
        }

        verify(growthRecordRepository).save(any(GrowthRecord.class));
    }

    @Test
    void addRecord_rejectsRecordDateBeforeBirthDate() {
        HealthProfile profile = HealthProfile.builder()
                .dateOfBirth(LocalDate.of(2020, 1, 1))
                .build();
        GrowthRecordCreateRequest request = GrowthRecordCreateRequest.builder()
                .recordDate(LocalDate.of(2019, 12, 31))
                .build();

        when(healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(1L)).thenReturn(Optional.of(profile));

        assertThrows(BadRequestException.class, () -> growthRecordService.addRecord(1L, request));

        verifyNoInteractions(growthRecordRepository, growthMapper);
    }

    @Test
    void addRecord_rejectsIncompleteProfileWithoutDateOfBirth() {
        HealthProfile profile = HealthProfile.builder().build();
        GrowthRecordCreateRequest request = GrowthRecordCreateRequest.builder()
                .recordDate(LocalDate.now(BUSINESS_ZONE))
                .weightKg(new java.math.BigDecimal("20.0"))
                .build();

        when(healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(1L)).thenReturn(Optional.of(profile));

        assertThrows(BadRequestException.class, () -> growthRecordService.addRecord(1L, request));
        verifyNoInteractions(growthRecordRepository, growthMapper);
    }

    @Test
    void addRecord_updatesExistingSameDayRecordIdempotently() {
        LocalDate businessToday = LocalDate.now(BUSINESS_ZONE);
        HealthProfile profile = HealthProfile.builder()
                .dateOfBirth(LocalDate.of(2020, 1, 1))
                .build();
        GrowthRecord existing = GrowthRecord.builder()
                .healthProfile(profile)
                .recordDate(businessToday)
                .heightCm(new java.math.BigDecimal("110.0"))
                .weightKg(new java.math.BigDecimal("20.0"))
                .build();
        existing.setId(44L);
        GrowthRecordCreateRequest request = GrowthRecordCreateRequest.builder()
                .recordDate(businessToday)
                .weightKg(new java.math.BigDecimal("21.0"))
                .build();
        GrowthRecordResponse mapped = GrowthRecordResponse.builder().build();

        when(healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(1L)).thenReturn(Optional.of(profile));
        when(growthRecordRepository.findByHealthProfileIdAndRecordDate(1L, businessToday))
                .thenReturn(Optional.of(existing));
        when(growthRecordRepository.save(existing)).thenReturn(existing);
        when(growthMapper.toResponse(existing)).thenReturn(mapped);

        growthRecordService.addRecord(1L, request);

        verify(growthRecordRepository).save(existing);
        org.junit.jupiter.api.Assertions.assertEquals(new java.math.BigDecimal("21.0"), existing.getWeightKg());
        org.junit.jupiter.api.Assertions.assertEquals(new java.math.BigDecimal("110.0"), existing.getHeightCm());
        org.junit.jupiter.api.Assertions.assertEquals(44L, existing.getId());
    }

    @Test
    void getGrowthChartData_handlesProfileWithoutDateOfBirth() {
        HealthProfile profile = HealthProfile.builder().build();
        GrowthRecord record = GrowthRecord.builder()
                .healthProfile(profile)
                .recordDate(LocalDate.now(BUSINESS_ZONE))
                .weightKg(new java.math.BigDecimal("20.0"))
                .build();

        when(healthProfileRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(profile));
        when(growthRecordRepository.findByHealthProfileIdOrderByRecordDateAsc(1L)).thenReturn(List.of(record));
        when(growthMapper.toResponse(record)).thenReturn(GrowthRecordResponse.builder().build());

        org.junit.jupiter.api.Assertions.assertDoesNotThrow(
                () -> growthRecordService.getGrowthChartData(1L));
    }
}

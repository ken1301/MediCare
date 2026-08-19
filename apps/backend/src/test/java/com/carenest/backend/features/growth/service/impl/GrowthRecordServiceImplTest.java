package com.carenest.backend.features.growth.service.impl;

import com.carenest.backend.core.exception.BadRequestException;
import com.carenest.backend.features.auth.entity.User;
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
import com.carenest.backend.features.notification.enums.NotificationType;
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

    @Test
    void addRecord_exactReplayOfAnomalousRecord_doesNotEmitDuplicateNotification() {
        LocalDate businessToday = LocalDate.now(BUSINESS_ZONE);
        User user = User.builder().fullName("Parent").build();
        user.setId(10L);
        HealthProfile profile = HealthProfile.builder()
                .user(user)
                .fullName("Baby")
                .dateOfBirth(LocalDate.of(2023, 1, 1))
                .build();
        profile.setId(1L);

        GrowthRecord existing = GrowthRecord.builder()
                .healthProfile(profile)
                .recordDate(businessToday)
                .heightCm(new java.math.BigDecimal("70.0"))
                .weightKg(new java.math.BigDecimal("5.0"))
                .headCircumferenceCm(new java.math.BigDecimal("40.0"))
                .build();
        existing.setId(44L);

        GrowthRecordCreateRequest request = GrowthRecordCreateRequest.builder()
                .recordDate(businessToday)
                .heightCm(new java.math.BigDecimal("70.0"))
                .weightKg(new java.math.BigDecimal("5.0"))
                .headCircumferenceCm(new java.math.BigDecimal("40.0"))
                .build();

        GrowthRecordResponse mapped = GrowthRecordResponse.builder()
                .id(44L)
                .build();

        WhoGrowthCalculatorService.LmsParameter param = new WhoGrowthCalculatorService.LmsParameter(0, 1.0, 10.0, 0.1);
        when(whoGrowthCalculatorService.getWfaParameter(org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.any())).thenReturn(param);
        when(whoGrowthCalculatorService.calculateZScore(org.mockito.ArgumentMatchers.anyDouble(), org.mockito.ArgumentMatchers.eq(param))).thenReturn(-3.0);
        when(whoGrowthCalculatorService.calculatePercentile(-3.0)).thenReturn(1.0);

        when(healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(1L)).thenReturn(Optional.of(profile));
        when(growthRecordRepository.findByHealthProfileIdAndRecordDate(1L, businessToday)).thenReturn(Optional.of(existing));
        when(growthRecordRepository.save(existing)).thenReturn(existing);
        when(growthMapper.toResponse(existing)).thenReturn(mapped);

        growthRecordService.addRecord(1L, request);

        verify(growthRecordRepository).save(existing);
        verifyNoInteractions(notificationService);
    }

    @Test
    void addRecord_changedAnomalousMeasurement_emitsNotification() {
        LocalDate businessToday = LocalDate.now(BUSINESS_ZONE);
        User user = User.builder().fullName("Parent").build();
        user.setId(10L);
        HealthProfile profile = HealthProfile.builder()
                .user(user)
                .fullName("Baby")
                .dateOfBirth(LocalDate.of(2023, 1, 1))
                .build();
        profile.setId(1L);

        GrowthRecord existing = GrowthRecord.builder()
                .healthProfile(profile)
                .recordDate(businessToday)
                .heightCm(new java.math.BigDecimal("70.0"))
                .weightKg(new java.math.BigDecimal("6.0"))
                .build();
        existing.setId(44L);

        GrowthRecordCreateRequest request = GrowthRecordCreateRequest.builder()
                .recordDate(businessToday)
                .weightKg(new java.math.BigDecimal("5.0"))
                .build();

        GrowthRecordResponse mapped = GrowthRecordResponse.builder()
                .id(44L)
                .build();

        WhoGrowthCalculatorService.LmsParameter param = new WhoGrowthCalculatorService.LmsParameter(0, 1.0, 10.0, 0.1);
        when(whoGrowthCalculatorService.getWfaParameter(org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.any())).thenReturn(param);
        when(whoGrowthCalculatorService.calculateZScore(org.mockito.ArgumentMatchers.anyDouble(), org.mockito.ArgumentMatchers.eq(param))).thenReturn(-3.0);
        when(whoGrowthCalculatorService.calculatePercentile(-3.0)).thenReturn(1.0);

        when(healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(1L)).thenReturn(Optional.of(profile));
        when(growthRecordRepository.findByHealthProfileIdAndRecordDate(1L, businessToday)).thenReturn(Optional.of(existing));
        when(growthRecordRepository.save(existing)).thenReturn(existing);
        when(growthMapper.toResponse(existing)).thenReturn(mapped);

        growthRecordService.addRecord(1L, request);

        verify(growthRecordRepository).save(existing);
        verify(notificationService).createNotificationForUser(
                org.mockito.ArgumentMatchers.eq(user),
                org.mockito.ArgumentMatchers.eq("Cảnh báo chỉ số tăng trưởng"),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.eq(NotificationType.GROWTH),
                org.mockito.ArgumentMatchers.eq("GROWTH_RECORD"),
                org.mockito.ArgumentMatchers.eq(44L));
    }

    @Test
    void addRecord_notesOnlyUpdateOnAnomalousRecord_doesNotEmitNotification() {
        LocalDate businessToday = LocalDate.now(BUSINESS_ZONE);
        User user = User.builder().fullName("Parent").build();
        user.setId(10L);
        HealthProfile profile = HealthProfile.builder()
                .user(user)
                .fullName("Baby")
                .dateOfBirth(LocalDate.of(2023, 1, 1))
                .build();
        profile.setId(1L);

        GrowthRecord existing = GrowthRecord.builder()
                .healthProfile(profile)
                .recordDate(businessToday)
                .heightCm(new java.math.BigDecimal("70.0"))
                .weightKg(new java.math.BigDecimal("5.0"))
                .notes("Old notes")
                .build();
        existing.setId(44L);

        GrowthRecordCreateRequest request = GrowthRecordCreateRequest.builder()
                .recordDate(businessToday)
                .notes("Updated notes only")
                .build();

        GrowthRecordResponse mapped = GrowthRecordResponse.builder()
                .id(44L)
                .build();

        WhoGrowthCalculatorService.LmsParameter param = new WhoGrowthCalculatorService.LmsParameter(0, 1.0, 10.0, 0.1);
        when(whoGrowthCalculatorService.getWfaParameter(org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.any())).thenReturn(param);
        when(whoGrowthCalculatorService.calculateZScore(org.mockito.ArgumentMatchers.anyDouble(), org.mockito.ArgumentMatchers.eq(param))).thenReturn(-3.0);
        when(whoGrowthCalculatorService.calculatePercentile(-3.0)).thenReturn(1.0);

        when(healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(1L)).thenReturn(Optional.of(profile));
        when(growthRecordRepository.findByHealthProfileIdAndRecordDate(1L, businessToday)).thenReturn(Optional.of(existing));
        when(growthRecordRepository.save(existing)).thenReturn(existing);
        when(growthMapper.toResponse(existing)).thenReturn(mapped);

        growthRecordService.addRecord(1L, request);

        verify(growthRecordRepository).save(existing);
        org.junit.jupiter.api.Assertions.assertEquals("Updated notes only", existing.getNotes());
        verifyNoInteractions(notificationService);
    }

    @Test
    void addRecord_newAnomalousRecord_emitsNotification() {
        LocalDate businessToday = LocalDate.now(BUSINESS_ZONE);
        User user = User.builder().fullName("Parent").build();
        user.setId(10L);
        HealthProfile profile = HealthProfile.builder()
                .user(user)
                .fullName("Baby")
                .dateOfBirth(LocalDate.of(2023, 1, 1))
                .build();
        profile.setId(1L);

        GrowthRecord savedRecord = GrowthRecord.builder()
                .healthProfile(profile)
                .recordDate(businessToday)
                .heightCm(new java.math.BigDecimal("70.0"))
                .weightKg(new java.math.BigDecimal("5.0"))
                .build();
        savedRecord.setId(55L);

        GrowthRecordCreateRequest request = GrowthRecordCreateRequest.builder()
                .recordDate(businessToday)
                .heightCm(new java.math.BigDecimal("70.0"))
                .weightKg(new java.math.BigDecimal("5.0"))
                .build();

        GrowthRecordResponse mapped = GrowthRecordResponse.builder()
                .id(55L)
                .build();

        WhoGrowthCalculatorService.LmsParameter param = new WhoGrowthCalculatorService.LmsParameter(0, 1.0, 10.0, 0.1);
        when(whoGrowthCalculatorService.getWfaParameter(org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.any())).thenReturn(param);
        when(whoGrowthCalculatorService.calculateZScore(org.mockito.ArgumentMatchers.anyDouble(), org.mockito.ArgumentMatchers.eq(param))).thenReturn(-3.0);
        when(whoGrowthCalculatorService.calculatePercentile(-3.0)).thenReturn(1.0);

        when(healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(1L)).thenReturn(Optional.of(profile));
        when(growthRecordRepository.findByHealthProfileIdAndRecordDate(1L, businessToday)).thenReturn(Optional.empty());
        when(growthRecordRepository.save(any(GrowthRecord.class))).thenReturn(savedRecord);
        when(growthMapper.toResponse(savedRecord)).thenReturn(mapped);

        growthRecordService.addRecord(1L, request);

        verify(growthRecordRepository).save(any(GrowthRecord.class));
        verify(notificationService).createNotificationForUser(
                org.mockito.ArgumentMatchers.eq(user),
                org.mockito.ArgumentMatchers.eq("Cảnh báo chỉ số tăng trưởng"),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.eq(NotificationType.GROWTH),
                org.mockito.ArgumentMatchers.eq("GROWTH_RECORD"),
                org.mockito.ArgumentMatchers.eq(55L));
    }
}

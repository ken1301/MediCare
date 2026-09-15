package com.medicare.backend.features.growth.service.impl;

import com.medicare.backend.core.api.ApiResponse;
import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.family.repository.FamilyMemberRepository;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.growth.controller.GrowthRecordController;
import com.medicare.backend.features.growth.dto.request.GrowthRecordCreateRequest;
import com.medicare.backend.features.growth.dto.response.GrowthChartResponse;
import com.medicare.backend.features.growth.dto.response.GrowthRecordResponse;
import com.medicare.backend.features.growth.entity.GrowthRecord;
import com.medicare.backend.features.growth.mapper.GrowthMapper;
import com.medicare.backend.features.growth.repository.GrowthRecordRepository;
import com.medicare.backend.features.growth.service.WhoGrowthCalculatorService;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import com.medicare.backend.features.notification.enums.NotificationType;
import com.medicare.backend.features.notification.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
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
    void addRecord_rejectsNullRequestBeforeAuthorizationOrPersistence() {
        assertThrows(BadRequestException.class, () -> growthRecordService.addRecord(1L, null));

        verifyNoInteractions(
                growthRecordRepository,
                healthProfileRepository,
                growthMapper,
                whoGrowthCalculatorService,
                notificationService,
                familyMemberRepository,
                familySecurityUtil
        );
    }

    @Test
    void addRecord_rejectsInvalidMeasurementsBeforeAuthorizationOrPersistence() {
        LocalDate today = LocalDate.now(BUSINESS_ZONE);

        assertThrows(BadRequestException.class, () -> growthRecordService.addRecord(1L,
                GrowthRecordCreateRequest.builder().recordDate(today)
                        .weightKg(new java.math.BigDecimal("150.01")).build()));
        assertThrows(BadRequestException.class, () -> growthRecordService.addRecord(1L,
                GrowthRecordCreateRequest.builder().recordDate(today)
                        .heightCm(new java.math.BigDecimal("30.01")).build()));
        assertThrows(BadRequestException.class, () -> growthRecordService.addRecord(1L,
                GrowthRecordCreateRequest.builder().recordDate(today)
                        .headCircumferenceCm(new java.math.BigDecimal("19.9")).build()));
        assertThrows(BadRequestException.class, () -> growthRecordService.addRecord(1L,
                GrowthRecordCreateRequest.builder().recordDate(today)
                        .weightKg(new java.math.BigDecimal("20.001")).build()));
        assertThrows(BadRequestException.class, () -> growthRecordService.addRecord(1L,
                GrowthRecordCreateRequest.builder().recordDate(today)
                        .notes("x".repeat(2001)).build()));

        verifyNoInteractions(
                growthRecordRepository,
                healthProfileRepository,
                growthMapper,
                whoGrowthCalculatorService,
                notificationService,
                familyMemberRepository,
                familySecurityUtil
        );
    }

    @Test
    void growthPaths_rejectNonPositiveProfileIdsBeforeAuthorization() {
        assertThrows(BadRequestException.class, () -> growthRecordService.addRecord(0L,
                GrowthRecordCreateRequest.builder().recordDate(LocalDate.now(BUSINESS_ZONE)).build()));
        assertThrows(BadRequestException.class, () -> growthRecordService.getGrowthRecords(-1L));
        assertThrows(BadRequestException.class, () -> growthRecordService.getGrowthRecordsPage(null, 0, 20));
        assertThrows(BadRequestException.class, () -> growthRecordService.getGrowthChartData(0L));
        assertThrows(BadRequestException.class, () -> growthRecordService.getGrowthChartDataPage(-2L, 0, 20));

        verifyNoInteractions(familySecurityUtil, healthProfileRepository, growthRecordRepository);
    }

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

        when(familySecurityUtil.checkCanReadHealthProfile(1L)).thenReturn(profile);
        when(growthRecordRepository.findByHealthProfileIdOrderByRecordDateAscIdAsc(1L)).thenReturn(List.of(record));
        when(growthMapper.toResponse(record)).thenReturn(GrowthRecordResponse.builder().build());

        org.junit.jupiter.api.Assertions.assertDoesNotThrow(
                () -> growthRecordService.getGrowthChartData(1L));
    }

    @Test
    void getGrowthChartData_skipsPercentilesWhenRecordPredatesProfileBirthDate() {
        HealthProfile profile = HealthProfile.builder()
                .dateOfBirth(LocalDate.of(2025, 2, 1))
                .build();
        GrowthRecord record = GrowthRecord.builder()
                .healthProfile(profile)
                .recordDate(LocalDate.of(2025, 1, 1))
                .weightKg(new java.math.BigDecimal("20.0"))
                .build();
        GrowthRecordResponse mapped = GrowthRecordResponse.builder().build();

        when(familySecurityUtil.checkCanReadHealthProfile(1L)).thenReturn(profile);
        when(growthRecordRepository.findByHealthProfileIdOrderByRecordDateAscIdAsc(1L)).thenReturn(List.of(record));
        when(growthMapper.toResponse(record)).thenReturn(mapped);

        growthRecordService.getGrowthChartData(1L);

        org.junit.jupiter.api.Assertions.assertFalse(mapped.getIsAnomalous());
        org.mockito.Mockito.verifyNoInteractions(whoGrowthCalculatorService);
    }

    @Test
    void getGrowthChartDataPage_preservesPaginationMetadata() {
        HealthProfile profile = HealthProfile.builder().build();
        GrowthRecord record = GrowthRecord.builder()
                .healthProfile(profile)
                .recordDate(LocalDate.now(BUSINESS_ZONE))
                .weightKg(new java.math.BigDecimal("20.0"))
                .build();

        when(familySecurityUtil.checkCanReadHealthProfile(1L)).thenReturn(profile);
        when(growthRecordRepository.findByHealthProfileIdOrderByRecordDateAscIdAsc(
                org.mockito.ArgumentMatchers.eq(1L), org.mockito.ArgumentMatchers.any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(record), PageRequest.of(1, 2), 5));
        when(growthMapper.toResponse(record)).thenReturn(GrowthRecordResponse.builder().build());

        PageResponse<GrowthChartResponse> result = growthRecordService.getGrowthChartDataPage(1L, 1, 2);

        org.junit.jupiter.api.Assertions.assertEquals(1, result.getPage());
        org.junit.jupiter.api.Assertions.assertEquals(2, result.getSize());
        org.junit.jupiter.api.Assertions.assertEquals(5, result.getTotalElements());
        org.junit.jupiter.api.Assertions.assertEquals(3, result.getTotalPages());
        org.junit.jupiter.api.Assertions.assertEquals(1, result.getContent().size());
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

    @Test
    void getGrowthRecords_unpaged_usesOriginalUnpagedRepositoryMethod() {
        HealthProfile profile = HealthProfile.builder().build();
        GrowthRecord record = GrowthRecord.builder()
                .healthProfile(profile)
                .recordDate(LocalDate.now(BUSINESS_ZONE))
                .build();
        record.setId(10L);

        when(familySecurityUtil.checkCanReadHealthProfile(1L)).thenReturn(profile);
        when(growthRecordRepository.findByHealthProfileIdOrderByRecordDateDescIdDesc(1L))
                .thenReturn(List.of(record));
        when(growthMapper.toResponse(record)).thenReturn(GrowthRecordResponse.builder().id(10L).build());

        List<GrowthRecordResponse> result = growthRecordService.getGrowthRecords(1L);

        org.junit.jupiter.api.Assertions.assertEquals(1, result.size());
        verify(growthRecordRepository).findByHealthProfileIdOrderByRecordDateDescIdDesc(1L);
    }

    @Test
    void getGrowthRecords_withCustomPageAndSize_usesGivenPageable() {
        HealthProfile profile = HealthProfile.builder().build();
        GrowthRecord record = GrowthRecord.builder()
                .healthProfile(profile)
                .recordDate(LocalDate.now(BUSINESS_ZONE))
                .build();
        record.setId(12L);

        when(familySecurityUtil.checkCanReadHealthProfile(1L)).thenReturn(profile);
        org.mockito.ArgumentCaptor<org.springframework.data.domain.Pageable> pageableCaptor =
                org.mockito.ArgumentCaptor.forClass(org.springframework.data.domain.Pageable.class);
        when(growthRecordRepository.findByHealthProfileIdOrderByRecordDateDescIdDesc(org.mockito.ArgumentMatchers.eq(1L), pageableCaptor.capture()))
                .thenReturn(new PageImpl<>(List.of(record), org.springframework.data.domain.PageRequest.of(2, 20), 41));
        when(growthMapper.toResponse(record)).thenReturn(GrowthRecordResponse.builder().id(12L).build());

        List<GrowthRecordResponse> result = growthRecordService.getGrowthRecords(1L, 2, 20);

        org.junit.jupiter.api.Assertions.assertEquals(1, result.size());
        Pageable captured = pageableCaptor.getValue();
        org.junit.jupiter.api.Assertions.assertEquals(2, captured.getPageNumber());
        org.junit.jupiter.api.Assertions.assertEquals(20, captured.getPageSize());
        org.junit.jupiter.api.Assertions.assertEquals("recordDate: DESC,id: DESC", captured.getSort().toString());
    }

    @Test
    void getGrowthRecords_withNegativePage_throwsBadRequestException() {
        assertThrows(BadRequestException.class, () -> growthRecordService.getGrowthRecords(1L, -1, 20));
        verifyNoInteractions(growthRecordRepository);
    }

    @Test
    void getGrowthRecords_withZeroOrNegativeSize_throwsBadRequestException() {
        assertThrows(BadRequestException.class, () -> growthRecordService.getGrowthRecords(1L, 0, 0));
        assertThrows(BadRequestException.class, () -> growthRecordService.getGrowthRecords(1L, 0, -5));
        verifyNoInteractions(growthRecordRepository);
    }

    @Test
    void getGrowthRecords_withSizeExceedingMax_throwsBadRequestException() {
        assertThrows(BadRequestException.class, () -> growthRecordService.getGrowthRecords(1L, 0, 101));
        verifyNoInteractions(growthRecordRepository);
    }

    @Test
    void controller_getGrowthRecords_withoutQueryParams_callsUnpagedServicePath() {
        GrowthRecordController controller = new GrowthRecordController(growthRecordService);
        HealthProfile profile = HealthProfile.builder().build();
        when(familySecurityUtil.checkCanReadHealthProfile(1L)).thenReturn(profile);
        when(growthRecordRepository.findByHealthProfileIdOrderByRecordDateDescIdDesc(1L)).thenReturn(List.of());

        ApiResponse<?> response = controller.getGrowthRecords(1L, null, null);

        org.junit.jupiter.api.Assertions.assertNotNull(response);
        verify(growthRecordRepository).findByHealthProfileIdOrderByRecordDateDescIdDesc(1L);
    }

    @Test
    void controller_getGrowthRecords_withPageAndSize_returnsPaginationMetadata() {
        GrowthRecordController controller = new GrowthRecordController(growthRecordService);
        HealthProfile profile = HealthProfile.builder().build();
        when(familySecurityUtil.checkCanReadHealthProfile(1L)).thenReturn(profile);
        when(growthRecordRepository.findByHealthProfileIdOrderByRecordDateDescIdDesc(
                org.mockito.ArgumentMatchers.eq(1L),
                org.mockito.ArgumentMatchers.any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), org.springframework.data.domain.PageRequest.of(1, 10), 21));

        ApiResponse<?> response = controller.getGrowthRecords(1L, 1, 10);

        PageResponse<?> page = (PageResponse<?>) response.getData();
        org.junit.jupiter.api.Assertions.assertEquals(1, page.getPage());
        org.junit.jupiter.api.Assertions.assertEquals(10, page.getSize());
        org.junit.jupiter.api.Assertions.assertEquals(21, page.getTotalElements());
        org.junit.jupiter.api.Assertions.assertEquals(3, page.getTotalPages());
        org.junit.jupiter.api.Assertions.assertFalse(page.isLast());
    }

    @Test
    void controller_getGrowthRecords_withOnlyPage_throwsBadRequestException() {
        GrowthRecordController controller = new GrowthRecordController(growthRecordService);
        assertThrows(BadRequestException.class, () -> controller.getGrowthRecords(1L, 0, null));
    }

    @Test
    void controller_getGrowthRecords_withOnlySize_throwsBadRequestException() {
        GrowthRecordController controller = new GrowthRecordController(growthRecordService);
        assertThrows(BadRequestException.class, () -> controller.getGrowthRecords(1L, null, 10));
    }

    @Test
    void getGrowthRecords_olderChild_populatesBmiPercentileAndHeightPercentileAndTriggersAnomaly() {
        HealthProfile profile = HealthProfile.builder()
                .dateOfBirth(LocalDate.of(2010, 1, 1))
                .build();
        profile.setId(1L);

        GrowthRecord record = GrowthRecord.builder()
                .healthProfile(profile)
                .recordDate(LocalDate.of(2020, 1, 1))
                .weightKg(new java.math.BigDecimal("40.0"))
                .heightCm(new java.math.BigDecimal("140.0"))
                .bmi(new java.math.BigDecimal("20.4"))
                .build();
        record.setId(100L);

        WhoGrowthCalculatorService.LmsParameter bmiParam = new WhoGrowthCalculatorService.LmsParameter(120, 1.0, 15.0, 0.1);
        WhoGrowthCalculatorService.LmsParameter lhfaParam = new WhoGrowthCalculatorService.LmsParameter(120, 1.0, 138.0, 0.1);

        when(familySecurityUtil.checkCanReadHealthProfile(1L)).thenReturn(profile);
        when(growthRecordRepository.findByHealthProfileIdOrderByRecordDateDescIdDesc(1L)).thenReturn(List.of(record));
        when(growthMapper.toResponse(record)).thenReturn(GrowthRecordResponse.builder().id(100L).build());

        when(whoGrowthCalculatorService.getBmiParameter(org.mockito.ArgumentMatchers.eq(120), org.mockito.ArgumentMatchers.any())).thenReturn(bmiParam);
        when(whoGrowthCalculatorService.calculateZScore(org.mockito.ArgumentMatchers.eq(20.4), org.mockito.ArgumentMatchers.eq(bmiParam))).thenReturn(3.0);
        when(whoGrowthCalculatorService.calculatePercentile(3.0)).thenReturn(98.5);

        when(whoGrowthCalculatorService.getLhfaParameter(org.mockito.ArgumentMatchers.eq(120), org.mockito.ArgumentMatchers.any())).thenReturn(lhfaParam);
        when(whoGrowthCalculatorService.calculateZScore(org.mockito.ArgumentMatchers.eq(140.0), org.mockito.ArgumentMatchers.eq(lhfaParam))).thenReturn(0.0);
        when(whoGrowthCalculatorService.calculatePercentile(0.0)).thenReturn(50.0);

        List<GrowthRecordResponse> results = growthRecordService.getGrowthRecords(1L);

        org.junit.jupiter.api.Assertions.assertEquals(1, results.size());
        GrowthRecordResponse response = results.get(0);

        org.junit.jupiter.api.Assertions.assertEquals(98.5, response.getBmiPercentile());
        org.junit.jupiter.api.Assertions.assertNull(response.getWeightPercentile());
        org.junit.jupiter.api.Assertions.assertEquals(50.0, response.getHeightPercentile());
        org.junit.jupiter.api.Assertions.assertEquals(Boolean.TRUE, response.getIsAnomalous());
    }

    @Test
    void getGrowthRecords_olderChild_triggersAnomalyWhenHeightIsOutlier() {
        HealthProfile profile = HealthProfile.builder()
                .dateOfBirth(LocalDate.of(2010, 1, 1))
                .build();
        profile.setId(1L);

        GrowthRecord record = GrowthRecord.builder()
                .healthProfile(profile)
                .recordDate(LocalDate.of(2020, 1, 1))
                .weightKg(new java.math.BigDecimal("30.0"))
                .heightCm(new java.math.BigDecimal("110.0"))
                .bmi(new java.math.BigDecimal("24.8"))
                .build();
        record.setId(101L);

        WhoGrowthCalculatorService.LmsParameter bmiParam = new WhoGrowthCalculatorService.LmsParameter(120, 1.0, 15.0, 0.1);
        WhoGrowthCalculatorService.LmsParameter lhfaParam = new WhoGrowthCalculatorService.LmsParameter(120, 1.0, 138.0, 0.1);

        when(familySecurityUtil.checkCanReadHealthProfile(1L)).thenReturn(profile);
        when(growthRecordRepository.findByHealthProfileIdOrderByRecordDateDescIdDesc(1L)).thenReturn(List.of(record));
        when(growthMapper.toResponse(record)).thenReturn(GrowthRecordResponse.builder().id(101L).build());

        when(whoGrowthCalculatorService.getBmiParameter(org.mockito.ArgumentMatchers.eq(120), org.mockito.ArgumentMatchers.any())).thenReturn(bmiParam);
        when(whoGrowthCalculatorService.calculateZScore(org.mockito.ArgumentMatchers.eq(24.8), org.mockito.ArgumentMatchers.eq(bmiParam))).thenReturn(0.0);
        when(whoGrowthCalculatorService.calculatePercentile(0.0)).thenReturn(50.0);

        when(whoGrowthCalculatorService.getLhfaParameter(org.mockito.ArgumentMatchers.eq(120), org.mockito.ArgumentMatchers.any())).thenReturn(lhfaParam);
        when(whoGrowthCalculatorService.calculateZScore(org.mockito.ArgumentMatchers.eq(110.0), org.mockito.ArgumentMatchers.eq(lhfaParam))).thenReturn(-3.0);
        when(whoGrowthCalculatorService.calculatePercentile(-3.0)).thenReturn(1.5);

        List<GrowthRecordResponse> results = growthRecordService.getGrowthRecords(1L);

        org.junit.jupiter.api.Assertions.assertEquals(1, results.size());
        GrowthRecordResponse response = results.get(0);

        org.junit.jupiter.api.Assertions.assertEquals(50.0, response.getBmiPercentile());
        org.junit.jupiter.api.Assertions.assertNull(response.getWeightPercentile());
        org.junit.jupiter.api.Assertions.assertEquals(1.5, response.getHeightPercentile());
        org.junit.jupiter.api.Assertions.assertEquals(Boolean.TRUE, response.getIsAnomalous());
    }
}

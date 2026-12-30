package com.medicare.backend.features.dashboard.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.same;
import static org.mockito.Mockito.when;

import com.medicare.backend.features.appointment.entity.Appointment;
import com.medicare.backend.features.appointment.repository.AppointmentRepository;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.dashboard.dto.response.DashboardResponse;
import com.medicare.backend.features.family.entity.Family;
import com.medicare.backend.features.family.repository.FamilyMemberRepository;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import com.medicare.backend.features.medication.entity.Medication;
import com.medicare.backend.features.medication.entity.MedicationLog;
import com.medicare.backend.features.medication.enums.MedicineUnit;
import com.medicare.backend.features.medication.repository.MedicationLogRepository;
import com.medicare.backend.features.notification.repository.NotificationRepository;
import com.medicare.backend.features.vaccination.repository.VaccinationDoseRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Collections;
import java.util.Optional;
import java.util.TimeZone;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

@ExtendWith(MockitoExtension.class)
class DashboardServiceImplTest {

    @Mock
    private MedicationLogRepository medicationLogRepository;

    @Mock
    private VaccinationDoseRepository vaccinationDoseRepository;

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private AppointmentRepository appointmentRepository;

    @Mock
    private FamilySecurityUtil familySecurityUtil;

    @Mock
    private HealthProfileRepository healthProfileRepository;

    @Mock
    private FamilyMemberRepository familyMemberRepository;

    @InjectMocks
    private DashboardServiceImpl dashboardService;

    @BeforeEach
    void setUp() {
        User currentUser = org.mockito.Mockito.mock(User.class);
        when(currentUser.getId()).thenReturn(1L);
        when(familySecurityUtil.getCurrentUser()).thenReturn(currentUser);
    }

    @Test
    void bothIdsAbsentUsesCurrentUsersPersonalProfile() {
        HealthProfile personalProfile = org.mockito.Mockito.mock(HealthProfile.class);
        when(personalProfile.getId()).thenReturn(10L);
        when(healthProfileRepository
                .findFirstByUserIdAndFamilyIsNullAndIsChildFalseAndDeletedAtIsNull(1L))
                .thenReturn(Optional.of(personalProfile));
        stubEmptyProfileTasks(10L);
        when(notificationRepository.countUnreadNotifications(1L)).thenReturn(5L);

        DashboardResponse response = dashboardService.getDashboardOverview(null, null);

        assertNotNull(response);
        assertEquals(5L, response.getUnreadNotifications());
        assertTrue(response.getTodayTasks().isEmpty());
        assertTrue(response.getTomorrowTasks().isEmpty());
        verify(healthProfileRepository)
                .findFirstByUserIdAndFamilyIsNullAndIsChildFalseAndDeletedAtIsNull(1L);
    }

    @Test
    void bothIdsAbsentReturnsEmptyDashboardWhenPersonalProfileDoesNotExist() {
        when(healthProfileRepository
                .findFirstByUserIdAndFamilyIsNullAndIsChildFalseAndDeletedAtIsNull(1L))
                .thenReturn(Optional.empty());

        DashboardResponse response = dashboardService.getDashboardOverview(null, null);

        assertEquals(0L, response.getUnreadNotifications());
        assertTrue(response.getTodayTasks().isEmpty());
        assertTrue(response.getTomorrowTasks().isEmpty());
        verifyNoInteractions(medicationLogRepository, vaccinationDoseRepository,
                appointmentRepository, notificationRepository);
    }

    @Test
    void familyOwnedProfileIsAcceptedForMatchingFamily() {
        HealthProfile profile = familyOwnedProfile(100L);
        when(healthProfileRepository.findByIdAndDeletedAtIsNull(10L))
                .thenReturn(Optional.of(profile));
        stubEmptyProfileTasks(10L);

        DashboardResponse response = dashboardService.getDashboardOverview(100L, 10L);

        assertNotNull(response);
        verify(familySecurityUtil).checkCanReadHealthProfileInFamily(same(profile), eq(100L), any(User.class));
        verify(familySecurityUtil, never()).checkUserBelongsToFamily(100L);
    }

    @Test
    void familyOwnedProfileIsRejectedForDifferentFamily() {
        HealthProfile profile = familyOwnedProfile(100L);
        when(healthProfileRepository.findByIdAndDeletedAtIsNull(10L))
                .thenReturn(Optional.of(profile));

        assertThrows(AccessDeniedException.class,
                () -> dashboardService.getDashboardOverview(200L, 10L));

        verifyNoInteractions(medicationLogRepository, vaccinationDoseRepository,
                appointmentRepository, notificationRepository);
    }

    @Test
    void familyOwnedProfileIsAcceptedWithoutFamilyContext() {
        HealthProfile profile = familyOwnedProfile(100L);
        when(healthProfileRepository.findByIdAndDeletedAtIsNull(10L))
                .thenReturn(Optional.of(profile));
        stubEmptyProfileTasks(10L);

        DashboardResponse response = dashboardService.getDashboardOverview(null, 10L);

        assertNotNull(response);
        verify(familySecurityUtil).checkCanReadHealthProfile(same(profile), any(User.class));
    }

    @Test
    void personalProfileIsAcceptedWhenOwnerBelongsToExactFamily() {
        HealthProfile profile = personalProfileOwnedBy(2L);
        when(healthProfileRepository.findByIdAndDeletedAtIsNull(10L))
                .thenReturn(Optional.of(profile));
        when(familyMemberRepository.existsByFamilyIdAndUserId(100L, 2L)).thenReturn(true);
        stubEmptyProfileTasks(10L);

        DashboardResponse response = dashboardService.getDashboardOverview(100L, 10L);

        assertNotNull(response);
        verify(familySecurityUtil).checkCanReadHealthProfileInFamily(same(profile), eq(100L), any(User.class));
    }

    @Test
    void personalProfileIsRejectedWhenOwnerDoesNotBelongToExactFamily() {
        HealthProfile profile = personalProfileOwnedBy(2L);
        when(healthProfileRepository.findByIdAndDeletedAtIsNull(10L))
                .thenReturn(Optional.of(profile));
        doThrow(new AccessDeniedException("denied"))
                .when(familySecurityUtil).checkCanReadHealthProfileInFamily(same(profile), eq(100L), any(User.class));

        assertThrows(AccessDeniedException.class,
                () -> dashboardService.getDashboardOverview(100L, 10L));

        verifyNoInteractions(medicationLogRepository, vaccinationDoseRepository,
                appointmentRepository, notificationRepository);
    }

    @Test
    void personalProfileIsRejectedWhenOwnerOutsideRequestedFamily() {
        HealthProfile profile = personalProfileOwnedBy(2L);
        when(healthProfileRepository.findByIdAndDeletedAtIsNull(10L))
                .thenReturn(Optional.of(profile));
        when(familyMemberRepository.existsByFamilyIdAndUserId(100L, 2L)).thenReturn(false);

        assertThrows(AccessDeniedException.class,
                () -> dashboardService.getDashboardOverview(100L, 10L));

        verifyNoInteractions(medicationLogRepository, vaccinationDoseRepository,
                appointmentRepository, notificationRepository);
    }

    @Test
    void dashboardBoundariesUseBusinessTimezoneWhenJvmIsUtc() {
        HealthProfile profile = familyOwnedProfile(100L);
        when(healthProfileRepository.findByIdAndDeletedAtIsNull(10L))
                .thenReturn(Optional.of(profile));
        stubEmptyProfileTasks(10L);

        TimeZone originalTimeZone = TimeZone.getDefault();
        ZoneId businessZone = ZoneId.of("Asia/Ho_Chi_Minh");
        LocalDate expectedToday = Instant.now().atZone(businessZone).toLocalDate();

        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
            dashboardService.getDashboardOverview(100L, 10L);
        } finally {
            TimeZone.setDefault(originalTimeZone);
        }

        ArgumentCaptor<Instant> startCaptor = ArgumentCaptor.forClass(Instant.class);
        ArgumentCaptor<Instant> endCaptor = ArgumentCaptor.forClass(Instant.class);
        verify(medicationLogRepository).findPendingTasksForProfileToday(
                eq(10L), any(), startCaptor.capture(), endCaptor.capture());

        assertEquals(expectedToday.atStartOfDay(businessZone).toInstant(), startCaptor.getValue());
        assertEquals(expectedToday.plusDays(2).atStartOfDay(businessZone).toInstant(), endCaptor.getValue());
    }

    @Test
    void appointmentAtDayAfterTomorrowBoundaryIsNotShownOnDashboard() {
        HealthProfile profile = familyOwnedProfile(100L);
        when(healthProfileRepository.findByIdAndDeletedAtIsNull(10L))
                .thenReturn(Optional.of(profile));
        when(medicationLogRepository.findPendingTasksForProfileToday(eq(10L), any(), any(), any()))
                .thenReturn(Collections.emptyList());
        when(vaccinationDoseRepository.findUpcomingDosesForProfileBetween(eq(10L), any(), any(), any()))
                .thenReturn(Collections.emptyList());

        ZoneId businessZone = ZoneId.of("Asia/Ho_Chi_Minh");
        LocalDate today = Instant.now().atZone(businessZone).toLocalDate();
        Instant dayAfterTomorrowBoundary = today.plusDays(2).atStartOfDay(businessZone).toInstant();
        Appointment appointment = org.mockito.Mockito.mock(Appointment.class);
        when(appointment.getAppointmentDate()).thenReturn(dayAfterTomorrowBoundary);
        when(appointmentRepository.findScheduledAppointmentsForProfileToday(
                eq(10L), any(), any(), any())).thenReturn(Collections.singletonList(appointment));

        DashboardResponse response = dashboardService.getDashboardOverview(100L, 10L);

        assertTrue(response.getTodayTasks().isEmpty());
        assertTrue(response.getTomorrowTasks().isEmpty());
    }

    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {
            "1 gói sau ăn, 2, SACHET, 1 gói sau ăn",
            "'  ', 2.50, ML, '2,5 ml'",
            "-, 1.00, TABLET, 1 viên",
            "-, 10, DROP, 10 giọt",
            "-, 2, -, -",
            "-, 2, OTHER, -",
            "-, -, ML, -",
    })
    void medicationTaskCarriesTheDose(
            String dosage, BigDecimal quantity, MedicineUnit unit, String expected) {
        HealthProfile profile = familyOwnedProfile(100L);
        when(healthProfileRepository.findByIdAndDeletedAtIsNull(10L))
                .thenReturn(Optional.of(profile));
        when(vaccinationDoseRepository.findUpcomingDosesForProfileBetween(eq(10L), any(), any(), any()))
                .thenReturn(Collections.emptyList());
        when(appointmentRepository.findScheduledAppointmentsForProfileToday(eq(10L), any(), any(), any()))
                .thenReturn(Collections.emptyList());
        Medication medication = new Medication();
        medication.setMedicineName("Thuốc giả lập");
        medication.setHealthProfile(profile);
        medication.setDosage(dosage);
        medication.setDoseQuantity(quantity);
        medication.setDoseUnit(unit);
        MedicationLog dose = new MedicationLog();
        dose.setId(24L);
        dose.setMedication(medication);
        dose.setScheduledTime(Instant.now());
        when(medicationLogRepository.findPendingTasksForProfileToday(eq(10L), any(), any(), any()))
                .thenReturn(Collections.singletonList(dose));

        DashboardResponse response = dashboardService.getDashboardOverview(100L, 10L);

        assertEquals(1, response.getTodayTasks().size());
        assertEquals(expected, response.getTodayTasks().get(0).getSubtitle());
    }

    private HealthProfile familyOwnedProfile(Long familyId) {
        HealthProfile profile = org.mockito.Mockito.mock(HealthProfile.class);
        Family family = org.mockito.Mockito.mock(Family.class);
        org.mockito.Mockito.lenient().when(family.getId()).thenReturn(familyId);
        org.mockito.Mockito.lenient().when(profile.getFamily()).thenReturn(family);
        return profile;
    }

    private HealthProfile personalProfileOwnedBy(Long ownerId) {
        HealthProfile profile = org.mockito.Mockito.mock(HealthProfile.class);
        User owner = org.mockito.Mockito.mock(User.class);
        org.mockito.Mockito.lenient().when(owner.getId()).thenReturn(ownerId);
        org.mockito.Mockito.lenient().when(profile.getUser()).thenReturn(owner);
        return profile;
    }

    private void stubEmptyProfileTasks(Long profileId) {
        when(medicationLogRepository.findPendingTasksForProfileToday(
                eq(profileId), any(), any(), any())).thenReturn(Collections.emptyList());
        when(vaccinationDoseRepository.findUpcomingDosesForProfileBetween(
                eq(profileId), any(), any(), any())).thenReturn(Collections.emptyList());
        when(appointmentRepository.findScheduledAppointmentsForProfileToday(
                eq(profileId), any(), any(), any())).thenReturn(Collections.emptyList());
    }
}

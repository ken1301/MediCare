package com.carenest.backend.features.medication.service.impl;

import com.carenest.backend.core.api.PageResponse;
import com.carenest.backend.core.exception.BadRequestException;
import com.carenest.backend.core.exception.ResourceNotFoundException;
import com.carenest.backend.features.cabinet.entity.CabinetMedicine;
import com.carenest.backend.features.cabinet.entity.MedicineCabinet;
import com.carenest.backend.features.cabinet.repository.CabinetMedicineRepository;
import com.carenest.backend.features.cabinet.repository.MedicineCabinetRepository;
import com.carenest.backend.features.family.util.FamilySecurityUtil;
import com.carenest.backend.features.healthprofile.entity.HealthProfile;
import com.carenest.backend.features.healthprofile.repository.HealthProfileRepository;
import com.carenest.backend.features.medication.dto.request.BatchCreateMedicationRequest;
import com.carenest.backend.features.medication.dto.request.CheckInMedicationRequest;
import com.carenest.backend.features.medication.dto.request.CreateMedicationRequest;
import com.carenest.backend.features.medication.dto.request.UpdateMedicationRequest;
import com.carenest.backend.features.medication.dto.response.MedicationLogResponse;
import com.carenest.backend.features.medication.dto.response.MedicationResponse;
import com.carenest.backend.features.medication.entity.Medication;
import com.carenest.backend.features.medication.entity.MedicationLog;
import com.carenest.backend.features.medication.enums.MedicationFrequency;
import com.carenest.backend.features.medication.enums.MedicationLogStatus;
import com.carenest.backend.features.medication.enums.MedicationStatus;
import com.carenest.backend.features.medication.mapper.MedicationMapper;
import com.carenest.backend.features.medication.repository.MedicationLogRepository;
import com.carenest.backend.features.medication.repository.MedicationRepository;
import com.carenest.backend.features.medication.service.MedicationService;
import com.carenest.backend.features.ocr.dto.response.ParsedMedicationDto;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.cache.CacheManager;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MedicationServiceImpl implements MedicationService {

    private static final int OPEN_ENDED_SCHEDULE_HORIZON_DAYS = 90;
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final MedicationRepository medicationRepository;
    private final MedicationLogRepository medicationLogRepository;
    private final HealthProfileRepository healthProfileRepository;
    private final MedicineCabinetRepository medicineCabinetRepository;
    private final CabinetMedicineRepository cabinetMedicineRepository;
    private final MedicationMapper medicationMapper;
    private final FamilySecurityUtil familySecurityUtil;
    private final CacheManager cacheManager;

    private void evictDashboardCache(HealthProfile profile) {
        if (profile != null && cacheManager.getCache("dashboard") != null) {
            for (Long familyId : familySecurityUtil.getFamilyIdsForProfile(profile)) {
                cacheManager.getCache("dashboard").evict(familyId);
            }
        }
    }

    private void evictDashboardCache(Long familyId) {
        if (familyId != null && cacheManager.getCache("dashboard") != null) {
            cacheManager.getCache("dashboard").evict(familyId);
        }
    }

    @Override
    @Transactional
    public MedicationResponse createMedication(Long profileId, CreateMedicationRequest request) {
        familySecurityUtil.checkCanWriteHealthProfile(profileId);

        HealthProfile profile = healthProfileRepository.findById(profileId)
                .orElseThrow(() -> new ResourceNotFoundException("HealthProfile", profileId));

        validateDates(request.getStartDate(), request.getEndDate());
        validateTimeSlots(request.getTimeSlots());
        validateSupportedFrequency(request.getFrequency());

        Medication medication = medicationMapper.toEntity(request);
        medication.setHealthProfile(profile);
        medication.setStatus(MedicationStatus.ACTIVE);

        medication = medicationRepository.save(medication);

        // Generate Logs
        generateLogsForMedication(medication);

        evictDashboardCache(profile);

        return medicationMapper.toMedicationResponse(medication);
    }

    @Override
    @Transactional
    public MedicationResponse updateMedication(Long medicationId, UpdateMedicationRequest request) {
        Medication medication = medicationRepository.findById(medicationId)
                .orElseThrow(() -> new ResourceNotFoundException("Medication", medicationId));

        familySecurityUtil.checkCanWriteHealthProfile(medication.getHealthProfile().getId());

        boolean terminal = medication.getStatus() == MedicationStatus.COMPLETED
                || medication.getStatus() == MedicationStatus.CANCELLED;
        if (terminal && hasChangedScheduleField(medication, request)) {
            throw new BadRequestException("Không thể thay đổi lịch của đơn thuốc đã kết thúc hoặc đã hủy");
        }

        boolean scheduleChanged = false;

        if (request.getMedicineName() != null) medication.setMedicineName(request.getMedicineName());
        if (request.getDosage() != null) medication.setDosage(request.getDosage());
        if (request.getNotes() != null) medication.setNotes(request.getNotes());

        if (!terminal && request.getFrequency() != null && request.getFrequency() != medication.getFrequency()) {
            validateSupportedFrequency(request.getFrequency());
            medication.setFrequency(request.getFrequency());
            scheduleChanged = true;
        }
        if (!terminal && request.getTimesPerDay() != null) {
            medication.setTimesPerDay(request.getTimesPerDay());
            scheduleChanged = true;
        }
        if (!terminal && request.getTimeSlots() != null) {
            validateTimeSlots(request.getTimeSlots());
            medication.setTimeSlots(medicationMapper.listToString(request.getTimeSlots()));
            scheduleChanged = true;
        }
        if (!terminal && (request.getStartDate() != null || request.getEndDate() != null)) {
            LocalDate start = request.getStartDate() != null ? request.getStartDate() : medication.getStartDate();
            LocalDate end = request.getEndDate() != null ? request.getEndDate() : medication.getEndDate();
            validateDates(start, end);
            medication.setStartDate(start);
            medication.setEndDate(end);
            scheduleChanged = true;
        }

        if (scheduleChanged) {
            validateSupportedFrequency(medication.getFrequency());
        }

        medication = medicationRepository.save(medication);

        if (scheduleChanged) {
            // Cascade Delete future pending logs and regenerate
            Instant now = Instant.now();
            List<MedicationLog> futureLogs = medicationLogRepository.findAllByMedicationId(medicationId)
                    .stream()
                    .filter(log -> log.getStatus() == MedicationLogStatus.PENDING && log.getScheduledTime().isAfter(now))
                    .collect(Collectors.toList());
            medicationLogRepository.deleteAll(futureLogs);

            // Re-generate from today onwards
            generateLogsForMedication(medication);
        }

        evictDashboardCache(medication.getHealthProfile());

        return medicationMapper.toMedicationResponse(medication);
    }

    private boolean hasChangedScheduleField(Medication medication, UpdateMedicationRequest request) {
        return request.getFrequency() != null && request.getFrequency() != medication.getFrequency()
                || request.getTimesPerDay() != null && !Objects.equals(request.getTimesPerDay(), medication.getTimesPerDay())
                || request.getStartDate() != null && !Objects.equals(request.getStartDate(), medication.getStartDate())
                || request.getEndDate() != null && !Objects.equals(request.getEndDate(), medication.getEndDate())
                || request.getTimeSlots() != null
                && !Objects.equals(medicationMapper.listToString(request.getTimeSlots()), medication.getTimeSlots());
    }

    @Override
    @Transactional
    public void completeMedication(Long medicationId) {
        Medication medication = medicationRepository.findById(medicationId)
                .orElseThrow(() -> new ResourceNotFoundException("Medication", medicationId));

        familySecurityUtil.checkCanWriteHealthProfile(medication.getHealthProfile().getId());

        if (medication.getStatus() == MedicationStatus.COMPLETED) {
            return;
        }
        if (medication.getStatus() == MedicationStatus.CANCELLED) {
            throw new com.carenest.backend.core.exception.BadRequestException(
                    "Không thể hoàn tất đơn thuốc đã hủy");
        }

        medication.setStatus(MedicationStatus.COMPLETED);
        medicationRepository.save(medication);

        // Cascade delete future pending logs
        Instant now = Instant.now();
        List<MedicationLog> futureLogs = medicationLogRepository.findAllByMedicationId(medicationId)
                .stream()
                .filter(log -> log.getStatus() == MedicationLogStatus.PENDING && log.getScheduledTime().isAfter(now))
                .collect(Collectors.toList());
        medicationLogRepository.deleteAll(futureLogs);

        evictDashboardCache(medication.getHealthProfile());
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<MedicationResponse> getMedicationsByProfile(Long profileId, Pageable pageable) {
        familySecurityUtil.checkCanReadHealthProfile(profileId);

        Page<MedicationResponse> page = medicationRepository.findAllByHealthProfileId(profileId, pageable)
                .map(medicationMapper::toMedicationResponse);
        return PageResponse.of(page);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MedicationLogResponse> getMedicationsForToday(Long profileId) {
        familySecurityUtil.checkCanReadHealthProfile(profileId);

        // Today's range in local timezone (assuming system default or Asia/Ho_Chi_Minh for simplicity)
        ZoneId zone = BUSINESS_ZONE;
        LocalDate today = LocalDate.now(zone);
        Instant startOfDay = today.atStartOfDay(zone).toInstant();
        Instant endOfDay = today.plusDays(1).atStartOfDay(zone).toInstant();

        // Get active medications for profile
        List<Medication> activeMeds = medicationRepository.findAllByHealthProfileId(profileId)
                .stream()
                .filter(m -> m.getStatus() == MedicationStatus.ACTIVE)
                .collect(Collectors.toList());

        List<MedicationLog> todaysLogs = new ArrayList<>();
        for (Medication med : activeMeds) {
             todaysLogs.addAll(medicationLogRepository.findAllByMedicationIdAndScheduledTimeBetween(med.getId(), startOfDay, endOfDay));
        }

        return todaysLogs.stream()
                .map(medicationMapper::toMedicationLogResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public void checkInMedicationLog(Long logId, CheckInMedicationRequest request) {
        MedicationLog log = medicationLogRepository.findById(logId)
                .orElseThrow(() -> new ResourceNotFoundException("MedicationLog", logId));

        familySecurityUtil.checkCanWriteHealthProfile(log.getMedication().getHealthProfile().getId());

        MedicationLogStatus oldStatus = log.getStatus();
        MedicationLogStatus newStatus = request.getStatus();
        MedicationStatus medicationStatus = log.getMedication().getStatus();

        if (medicationStatus != MedicationStatus.ACTIVE && oldStatus != newStatus) {
            throw new BadRequestException("Không thể đổi trạng thái nhật ký của đơn thuốc đã kết thúc hoặc đã hủy");
        }

        if (oldStatus == newStatus) {
            if (request.getNotes() != null) {
                log.setNotes(request.getNotes());
                medicationLogRepository.save(log);
            }
            return;
        }

        log.setStatus(newStatus);
        if (newStatus == MedicationLogStatus.TAKEN) {
            log.setTakenTime(Instant.now());

            // Tự động trừ thuốc trong tủ của gia đình khi đánh dấu đã uống thuốc
            HealthProfile profile = log.getMedication().getHealthProfile();
            if (profile.getFamily() != null) {
                Long familyId = profile.getFamily().getId();
                medicineCabinetRepository.findByFamilyId(familyId).ifPresent(cabinet -> {
                    String medicineName = log.getMedication().getMedicineName();
                    cabinetMedicineRepository.findByCabinetIdAndMedicineNameIgnoreCase(cabinet.getId(), medicineName)
                            .ifPresent(cabMed -> {
                                int doseQty = parseDosageQuantity(log.getMedication().getDosage());
                                cabMed.setQuantity(Math.max(0, cabMed.getQuantity() - doseQty));
                                cabinetMedicineRepository.save(cabMed);
                            });
                });
            }
        } else {
            log.setTakenTime(null);

            // Tự động cộng trả lại thuốc vào tủ gia đình nếu trước đó đã đánh dấu TAKEN
            if (oldStatus == MedicationLogStatus.TAKEN) {
                HealthProfile profile = log.getMedication().getHealthProfile();
                if (profile.getFamily() != null) {
                    Long familyId = profile.getFamily().getId();
                    medicineCabinetRepository.findByFamilyId(familyId).ifPresent(cabinet -> {
                        String medicineName = log.getMedication().getMedicineName();
                        cabinetMedicineRepository.findByCabinetIdAndMedicineNameIgnoreCase(cabinet.getId(), medicineName)
                                .ifPresent(cabMed -> {
                                    int doseQty = parseDosageQuantity(log.getMedication().getDosage());
                                    cabMed.setQuantity(cabMed.getQuantity() + doseQty);
                                    cabinetMedicineRepository.save(cabMed);
                                });
                    });
                }
            }
        }

        if (request.getNotes() != null) {
            log.setNotes(request.getNotes());
        }

        medicationLogRepository.save(log);

        evictDashboardCache(log.getMedication().getHealthProfile());
    }

    private int parseDosageQuantity(String dosage) {
        if (dosage == null || dosage.trim().isEmpty()) {
            return 1; // Mặc định 1 nếu trống
        }

        String clean = dosage.trim().replaceAll(",", ".");

        // Khớp số hoặc phân số ở đầu chuỗi (ví dụ: "1", "2.5", "1/2", "0.5")
        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile("^(\\d+(?:\\.\\d+)?|\\d+/\\d+)");
        java.util.regex.Matcher matcher = pattern.matcher(clean);

        if (matcher.find()) {
            String val = matcher.group(1);
            if (val.contains("/")) {
                String[] parts = val.split("/");
                try {
                    double num = Double.parseDouble(parts[0]);
                    double den = Double.parseDouble(parts[1]);
                    return (int) Math.max(1, Math.round(num / den));
                } catch (Exception e) {
                    return 1;
                }
            } else {
                try {
                    double valDouble = Double.parseDouble(val);
                    return (int) Math.max(1, Math.round(valDouble));
                } catch (Exception e) {
                    return 1;
                }
            }
        }
        return 1; // Fallback mặc định là 1 nếu không tìm thấy số
    }

    private void generateLogsForMedication(Medication medication) {
        validateSupportedFrequency(medication.getFrequency());

        if (medication.getFrequency() == MedicationFrequency.AS_NEEDED) {
            return;
        }

        ZoneId zone = BUSINESS_ZONE;
        LocalDate currentGenDate = LocalDate.now(zone);

        // Start from today or startDate, whichever is later
        if (medication.getStartDate().isAfter(currentGenDate)) {
            currentGenDate = medication.getStartDate();
        }

        LocalDate calcEndDate = medication.getEndDate();
        LocalDate maxEndDate = currentGenDate.plusDays(OPEN_ENDED_SCHEDULE_HORIZON_DAYS);

        if (calcEndDate == null || calcEndDate.isAfter(maxEndDate)) {
            calcEndDate = maxEndDate;
        }

        List<String> timeSlots = medicationMapper.stringToList(medication.getTimeSlots());
        if (timeSlots == null || timeSlots.isEmpty()) return;

        List<MedicationLog> newLogs = new ArrayList<>();
        int stepDays = getStepDays(medication.getFrequency());

        // Simple scheduling: jump by stepDays
        // For EXACT_DAYS (Specific days of week), logic would be more complex. Here we handle basic intervals.
        while (!currentGenDate.isAfter(calcEndDate)) {
             boolean shouldGenerateToday = true;

             if (shouldGenerateToday) {
                 for (String timeStr : timeSlots) {
                     LocalTime time = LocalTime.parse(timeStr); // format HH:mm
                     Instant scheduledTime = currentGenDate.atTime(time).atZone(zone).toInstant();

                     // Don't generate if time already passed today
                     if (scheduledTime.isAfter(Instant.now())) {
                         // Check if log already exists to prevent duplicates on update
                         if (!medicationLogRepository.existsByMedicationIdAndScheduledTime(medication.getId(), scheduledTime)) {
                             MedicationLog log = MedicationLog.builder()
                                     .medication(medication)
                                     .scheduledTime(scheduledTime)
                                     .status(MedicationLogStatus.PENDING)
                                     .build();
                             newLogs.add(log);
                         }
                     }
                 }
             }

             if (stepDays > 0) {
                 currentGenDate = currentGenDate.plusDays(stepDays);
             } else {
                 break; // Prevent infinite loop if frequency logic fails
             }
        }

        if (!newLogs.isEmpty()) {
            medicationLogRepository.saveAll(newLogs);
        }
    }

    private int getStepDays(MedicationFrequency frequency) {
        switch (frequency) {
            case AS_NEEDED: return 0; // No schedule
            case EVERY_OTHER_DAY: return 2;
            case WEEKLY: return 7;
            case SPECIFIC_DAYS:
                throw new BadRequestException("SPECIFIC_DAYS requires an explicit weekday selection");
            case CUSTOM:
                throw new BadRequestException("CUSTOM requires an explicit scheduling contract");
            case DAILY:
            default:
                return 1;
        }
    }

    private void validateDates(LocalDate start, LocalDate end) {
        if (end != null && end.isBefore(start)) {
            throw new BadRequestException("Ngày kết thúc không được trước ngày bắt đầu");
        }
    }

    private void validateTimeSlots(List<String> timeSlots) {
        if (timeSlots == null || timeSlots.isEmpty()) return;
        for (String time : timeSlots) {
            try {
                LocalTime.parse(time);
            } catch (DateTimeParseException e) {
                throw new BadRequestException("Định dạng giờ không hợp lệ. Vui lòng dùng HH:mm (VD: 08:00)");
            }
        }
    }

    private void validateSupportedFrequency(MedicationFrequency frequency) {
        if (frequency == MedicationFrequency.SPECIFIC_DAYS) {
            throw new BadRequestException("SPECIFIC_DAYS requires an explicit weekday selection");
        }
        if (frequency == MedicationFrequency.CUSTOM) {
            throw new BadRequestException("CUSTOM requires an explicit scheduling contract");
        }
    }
    @Override
    @Transactional
    public void createBatchFromOcr(BatchCreateMedicationRequest request) {
        // [QUY TẮC 3]: Xác nhận bảo mật sở hữu HealthProfile và Family
        familySecurityUtil.checkHealthProfileBelongsToFamily(request.getHealthProfileId(), request.getFamilyId());

        HealthProfile profile = healthProfileRepository.findById(request.getHealthProfileId())
                .orElseThrow(() -> new ResourceNotFoundException("Hồ sơ sức khỏe", request.getHealthProfileId()));

        // Tủ thuốc (Module 9)
        // Validate the complete batch before creating any cabinet or medication rows.
        request.getMedications().forEach(dto -> validateSupportedFrequency(dto.getFrequency()));

        MedicineCabinet cabinet = medicineCabinetRepository.findByFamilyId(request.getFamilyId())
                .orElseGet(() -> {
                    MedicineCabinet newCabinet = MedicineCabinet.builder()
                            .family(profile.getFamily())
                            .name("Tủ thuốc gia đình")
                            .build();
                    return medicineCabinetRepository.save(newCabinet);
                });

        // Vòng lặp Transactional lưu hàng loạt
        for (ParsedMedicationDto dto : request.getMedications()) {
            // 1. Đồng bộ Tủ thuốc
            CabinetMedicine cabMed = cabinetMedicineRepository.findByCabinetIdAndMedicineNameIgnoreCase(cabinet.getId(), dto.getMedicineName())
                    .orElse(CabinetMedicine.builder()
                            .cabinet(cabinet)
                            .medicineName(dto.getMedicineName())
                            .unit(dto.getUnit() != null ? dto.getUnit() : "Viên")
                            .quantity(0)
                            .build());

            cabMed.setQuantity(cabMed.getQuantity() + (dto.getTotalQuantity() != null ? dto.getTotalQuantity() : 0));
            cabinetMedicineRepository.save(cabMed);

            // 2. Tạo Kế hoạch uống thuốc (Medication Plan)
            Medication medication = Medication.builder()
                    .healthProfile(profile)
                    .medicineName(dto.getMedicineName())
                    .dosage(dto.getDosage())
                    .frequency(dto.getFrequency() != null ? dto.getFrequency() : MedicationFrequency.DAILY)
                    .timesPerDay(dto.getTimesPerDay() != null ? dto.getTimesPerDay() : 1)
                    .startDate(LocalDate.now(BUSINESS_ZONE))
                    .endDate(LocalDate.now(BUSINESS_ZONE).plusDays(dto.getDurationDays() != null ? dto.getDurationDays() : 7))
                    .status(MedicationStatus.ACTIVE)
                    .notes(dto.getNotes())
                    // LLM might not know exact timeslots, we put a default one or leave empty and let User edit later
                    .timeSlots("08:00") // Default morning
                    .build();
            medication = medicationRepository.save(medication);

            // 3. Sinh Kế hoạch nhắc nhở (MedicationLog)
            generateLogsForMedication(medication);
        }

        evictDashboardCache(request.getFamilyId());
    }

    @Override
    @Transactional
    public void deleteMedication(Long medicationId) {
        Medication medication = medicationRepository.findById(medicationId)
                .orElseThrow(() -> new ResourceNotFoundException("Medication", medicationId));

        familySecurityUtil.checkCanWriteHealthProfile(medication.getHealthProfile().getId());

        // Delete all logs first
        List<MedicationLog> logs = medicationLogRepository.findAllByMedicationId(medicationId);
        medicationLogRepository.deleteAll(logs);

        // Delete medication plan
        medicationRepository.delete(medication);

        evictDashboardCache(medication.getHealthProfile());
    }
}

package com.medicare.backend.features.medication.service.impl;

import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.DuplicateResourceException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.cabinet.repository.CabinetMedicineRepository;
import com.medicare.backend.features.cabinet.repository.MedicineCabinetRepository;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import com.medicare.backend.features.medication.dto.request.CheckInMedicationRequest;
import com.medicare.backend.features.medication.dto.request.CreateMedicationRequest;
import com.medicare.backend.features.medication.dto.request.UpdateMedicationRequest;
import com.medicare.backend.features.medication.dto.response.MedicationLogResponse;
import com.medicare.backend.features.medication.dto.response.MedicationResponse;
import com.medicare.backend.features.medication.entity.Medication;
import com.medicare.backend.features.medication.entity.MedicationCreateIdempotencyRecord;
import com.medicare.backend.features.medication.entity.MedicationLog;
import com.medicare.backend.features.medication.enums.MedicationFrequency;
import com.medicare.backend.features.medication.enums.MedicationLogStatus;
import com.medicare.backend.features.medication.enums.MedicationStatus;
import com.medicare.backend.features.medication.mapper.MedicationMapper;
import com.medicare.backend.features.medication.repository.MedicationLogRepository;
import com.medicare.backend.features.medication.repository.MedicationCreateIdempotencyRecordRepository;
import com.medicare.backend.features.medication.repository.MedicationRepository;
import com.medicare.backend.features.medication.service.MedicationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.cache.CacheManager;

import com.medicare.backend.features.cabinet.entity.CabinetMedicine;
import com.medicare.backend.features.cabinet.entity.MedicineCabinet;
import com.medicare.backend.features.medication.enums.MedicineUnit;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class MedicationServiceImpl implements MedicationService {

    private static final int OPEN_ENDED_SCHEDULE_HORIZON_DAYS = 90;
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final BigDecimal MAX_TYPED_QUANTITY = new BigDecimal("999999999.999");
    private static final java.util.regex.Pattern STRICT_HH_MM_PATTERN = java.util.regex.Pattern.compile("^([01]\\d|2[0-3]):[0-5]\\d$");
    private static final int MAX_MEDICINE_NAME_LENGTH = 200;
    private static final int MAX_DOSAGE_LENGTH = 100;
    private static final int MAX_MEDICATION_NOTE_LENGTH = 2000;
    private static final String IDEMPOTENCY_NAMESPACE = "medication-create:";
    private static final String IDEMPOTENCY_COMPLETED = "COMPLETED";
    private static final int MAX_IDEMPOTENCY_KEY_LENGTH = 128;

    private final MedicationRepository medicationRepository;
    private final MedicationLogRepository medicationLogRepository;
    private final HealthProfileRepository healthProfileRepository;
    private final MedicineCabinetRepository medicineCabinetRepository;
    private final CabinetMedicineRepository cabinetMedicineRepository;
    private final MedicationMapper medicationMapper;
    private final FamilySecurityUtil familySecurityUtil;
    private final CacheManager cacheManager;
    private final MedicationCreateIdempotencyRecordRepository medicationCreateIdempotencyRecordRepository;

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
        return createMedication(profileId, request, null);
    }

    @Override
    @Transactional
    public MedicationResponse createMedication(
            Long profileId,
            CreateMedicationRequest request,
            String idempotencyKey
    ) {
        if (request == null) {
            throw new BadRequestException("Medication request is required");
        }
        requirePositiveId(profileId, "Health profile id");
        validateMedicationTextLengths(request.getMedicineName(), request.getDosage(), request.getNotes());
        familySecurityUtil.checkCanWriteHealthProfile(profileId);

        HealthProfile profile = healthProfileRepository.findById(profileId)
                .orElseThrow(() -> new ResourceNotFoundException("HealthProfile", profileId));

        validateDates(request.getStartDate(), request.getEndDate());
        validateSupportedFrequency(request.getFrequency());
        validateTimeSlots(request.getTimeSlots());
        validateScheduleFields(request.getFrequency(), request.getTimesPerDay(), request.getTimeSlots());
        validateDose(request.getDoseQuantity(), request.getDoseUnit());

        if (idempotencyKey == null) {
            return createMedicationForProfile(profile, request, null);
        }

        String normalizedKey = idempotencyKey.trim();
        if (normalizedKey.isEmpty() || normalizedKey.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
            throw new BadRequestException("X-Idempotency-Key must be non-blank and at most 128 characters");
        }
        if (medicationCreateIdempotencyRecordRepository == null) {
            throw new IllegalStateException("Medication create idempotency repository is not configured");
        }

        User currentUser = familySecurityUtil.getCurrentUser();
        String keyHash = sha256Hex(IDEMPOTENCY_NAMESPACE + normalizedKey);
        String requestHash = hashMedicationCreateRequest(request);
        int claimed = medicationCreateIdempotencyRecordRepository.tryClaim(
                currentUser.getId(), profileId, keyHash, requestHash);

        if (claimed == 0) {
            MedicationCreateIdempotencyRecord existing = medicationCreateIdempotencyRecordRepository
                    .findByUserIdAndHealthProfileIdAndKeyHash(currentUser.getId(), profileId, keyHash)
                    .orElseThrow(() -> new DuplicateResourceException(
                            "Yêu cầu tạo thuốc với khóa này đang được xử lý, vui lòng thử lại."));
            return replayMedicationCreate(existing, profileId, requestHash);
        }

        MedicationCreateIdempotencyRecord claim = medicationCreateIdempotencyRecordRepository
                .findByUserIdAndHealthProfileIdAndKeyHash(currentUser.getId(), profileId, keyHash)
                .orElseThrow(() -> new IllegalStateException("Medication idempotency claim was not persisted"));

        return createMedicationForProfile(profile, request, claim);
    }

    private MedicationResponse createMedicationForProfile(
            HealthProfile profile,
            CreateMedicationRequest request,
            MedicationCreateIdempotencyRecord idempotencyRecord
    ) {
        Medication medication = medicationMapper.toEntity(request);
        medication.setHealthProfile(profile);
        medication.setStatus(MedicationStatus.ACTIVE);

        medication = medicationRepository.save(medication);

        // Generate Logs
        generateLogsForMedication(medication);

        evictDashboardCache(profile);

        MedicationResponse response = medicationMapper.toMedicationResponse(medication);
        if (idempotencyRecord != null) {
            idempotencyRecord.setStatus(IDEMPOTENCY_COMPLETED);
            idempotencyRecord.setMedicationId(medication.getId());
            medicationCreateIdempotencyRecordRepository.save(idempotencyRecord);
        }
        return response;
    }

    private MedicationResponse replayMedicationCreate(
            MedicationCreateIdempotencyRecord record,
            Long profileId,
            String requestHash
    ) {
        if (!requestHash.equals(record.getRequestHash())) {
            throw new DuplicateResourceException(
                    "X-Idempotency-Key đã được dùng cho nội dung tạo thuốc khác.");
        }
        if (!IDEMPOTENCY_COMPLETED.equals(record.getStatus()) || record.getMedicationId() == null) {
            throw new DuplicateResourceException(
                    "Yêu cầu tạo thuốc với khóa này đang được xử lý hoặc tài nguyên đã bị xóa.");
        }

        Medication medication = medicationRepository.findById(record.getMedicationId())
                .orElseThrow(() -> new DuplicateResourceException(
                        "Khóa tạo thuốc này đã được dùng; hãy tạo khóa mới cho lần nhập khác."));
        if (medication.getHealthProfile() == null
                || !profileId.equals(medication.getHealthProfile().getId())) {
            throw new DuplicateResourceException("Khóa tạo thuốc không khớp hồ sơ yêu cầu.");
        }
        return medicationMapper.toMedicationResponse(medication);
    }

    private String hashMedicationCreateRequest(CreateMedicationRequest request) {
        StringBuilder canonicalPayload = new StringBuilder();
        appendHashField(canonicalPayload, request.getMedicineName());
        appendHashField(canonicalPayload, request.getDosage());
        appendHashField(canonicalPayload, request.getDoseQuantity() == null
                ? null : request.getDoseQuantity().stripTrailingZeros().toPlainString());
        appendHashField(canonicalPayload, request.getDoseUnit() == null
                ? null : request.getDoseUnit().name());
        appendHashField(canonicalPayload, request.getFrequency() == null
                ? null : request.getFrequency().name());
        appendHashField(canonicalPayload, request.getTimesPerDay() == null
                ? null : request.getTimesPerDay().toString());
        if (request.getTimeSlots() == null) {
            appendHashField(canonicalPayload, null);
        } else {
            appendHashField(canonicalPayload, Integer.toString(request.getTimeSlots().size()));
            request.getTimeSlots().forEach(timeSlot -> appendHashField(canonicalPayload, timeSlot));
        }
        appendHashField(canonicalPayload, request.getStartDate() == null
                ? null : request.getStartDate().toString());
        appendHashField(canonicalPayload, request.getEndDate() == null
                ? null : request.getEndDate().toString());
        appendHashField(canonicalPayload, request.getNotes());
        return sha256Hex(canonicalPayload.toString());
    }

    private void appendHashField(StringBuilder payload, String value) {
        if (value == null) {
            payload.append("-1:");
            return;
        }
        payload.append(value.length()).append(':').append(value);
    }

    private String sha256Hex(String value) {
        return sha256Hex(value.getBytes(StandardCharsets.UTF_8));
    }

    private String sha256Hex(byte[] value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    @Override
    @Transactional
    public MedicationResponse updateMedication(Long medicationId, UpdateMedicationRequest request) {
        if (request == null) {
            throw new BadRequestException("Medication update request is required");
        }
        requirePositiveId(medicationId, "Medication id");
        validateMedicationTextLengths(request.getMedicineName(), request.getDosage(), request.getNotes());
        Medication medication = medicationRepository.findByIdForUpdate(medicationId)
                .orElseThrow(() -> new ResourceNotFoundException("Medication", medicationId));

        familySecurityUtil.checkCanWriteHealthProfile(medication.getHealthProfile().getId());

        boolean terminal = medication.getStatus() == MedicationStatus.COMPLETED
                || medication.getStatus() == MedicationStatus.CANCELLED;
        if (terminal && hasChangedScheduleField(medication, request)) {
            throw new BadRequestException("Không thể thay đổi lịch của đơn thuốc đã kết thúc hoặc đã hủy");
        }

        boolean isScheduleFieldSupplied = request.getFrequency() != null
                || request.getTimesPerDay() != null
                || request.getTimeSlots() != null
                || request.getStartDate() != null
                || request.getEndDate() != null;

        if (isScheduleFieldSupplied) {
            MedicationFrequency targetFrequency = request.getFrequency() != null ? request.getFrequency() : medication.getFrequency();
            validateSupportedFrequency(targetFrequency);

            if (request.getTimeSlots() != null) {
                validateTimeSlots(request.getTimeSlots());
            }

            Integer targetTimesPerDay = request.getTimesPerDay() != null ? request.getTimesPerDay() : medication.getTimesPerDay();
            List<String> targetTimeSlots = request.getTimeSlots() != null ? request.getTimeSlots() : medicationMapper.stringToList(medication.getTimeSlots());

            validateScheduleFields(targetFrequency, targetTimesPerDay, targetTimeSlots);
        }

        boolean scheduleChanged = false;

        if (request.getMedicineName() != null) medication.setMedicineName(request.getMedicineName());
        if (request.getDosage() != null) medication.setDosage(request.getDosage());
        if (request.getNotes() != null) medication.setNotes(request.getNotes());

        if (request.getDoseQuantity() != null || request.getDoseUnit() != null) {
            BigDecimal targetQty = request.getDoseQuantity() != null ? request.getDoseQuantity() : medication.getDoseQuantity();
            MedicineUnit targetUnit = request.getDoseUnit() != null ? request.getDoseUnit() : medication.getDoseUnit();
            validateDose(targetQty, targetUnit);
            medication.setDoseQuantity(targetQty);
            medication.setDoseUnit(targetUnit);
        }

        if (!terminal && request.getFrequency() != null && request.getFrequency() != medication.getFrequency()) {
            medication.setFrequency(request.getFrequency());
            scheduleChanged = true;
        }
        if (!terminal && request.getTimesPerDay() != null) {
            medication.setTimesPerDay(request.getTimesPerDay());
            scheduleChanged = true;
        }
        if (!terminal && request.getTimeSlots() != null) {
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
        requirePositiveId(medicationId, "Medication id");
        Medication medication = medicationRepository.findByIdForUpdate(medicationId)
                .orElseThrow(() -> new ResourceNotFoundException("Medication", medicationId));

        familySecurityUtil.checkCanWriteHealthProfile(medication.getHealthProfile().getId());

        if (medication.getStatus() == MedicationStatus.COMPLETED) {
            return;
        }
        if (medication.getStatus() == MedicationStatus.CANCELLED) {
            throw new com.medicare.backend.core.exception.BadRequestException(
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
    @Transactional
    public void maintainOpenEndedMedicationSchedules() {
        List<Medication> openEndedMedications = medicationRepository
                .findAllByStatusAndEndDateIsNull(MedicationStatus.ACTIVE);

        for (Medication medication : openEndedMedications) {
            try {
                generateLogsForMedication(medication);
            } catch (RuntimeException ex) {
                log.warn("Medication schedule maintenance failed (exception={})", ex.getClass().getSimpleName());
            }
        }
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
    public MedicationLogResponse getMedicationLog(Long profileId, Long logId) {
        familySecurityUtil.checkCanReadHealthProfile(profileId);
        return medicationLogRepository.findByIdAndMedicationHealthProfileId(logId, profileId)
                .map(medicationMapper::toMedicationLogResponse)
                .orElseThrow(() -> new ResourceNotFoundException("MedicationLog", logId));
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

        List<MedicationLog> todaysLogs = medicationLogRepository
                .findAllActiveByProfileIdAndScheduledTimeBetween(
                        profileId, MedicationStatus.ACTIVE, startOfDay, endOfDay);

        return todaysLogs.stream()
                .map(medicationMapper::toMedicationLogResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public void checkInMedicationLog(Long logId, CheckInMedicationRequest request) {
        if (request == null || request.getStatus() == null) {
            throw new BadRequestException("Trạng thái không được để trống");
        }
        requirePositiveId(logId, "Medication log id");
        validateMaxLength(request.getNotes(), MAX_MEDICATION_NOTE_LENGTH,
                "Notes must not exceed 2000 characters");

        MedicationLog log = medicationLogRepository.findByIdForUpdate(logId)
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
        if (request.getNotes() != null) {
            log.setNotes(request.getNotes());
        }

        if (newStatus == MedicationLogStatus.TAKEN) {
            log.setTakenTime(Instant.now());

            Medication med = log.getMedication();
            if (med.getDoseQuantity() != null && med.getDoseUnit() != null) {
                HealthProfile profile = med.getHealthProfile();
                if (profile != null && profile.getFamily() != null) {
                    Long familyId = profile.getFamily().getId();
                    Optional<MedicineCabinet> cabinetOpt = medicineCabinetRepository.findByFamilyId(familyId);
                    if (cabinetOpt.isPresent()) {
                        MedicineCabinet cabinet = cabinetOpt.get();
                        Optional<CabinetMedicine> cabMedOpt = cabinetMedicineRepository
                                .findByCabinetIdAndMedicineNameIgnoreCaseForUpdate(cabinet.getId(), med.getMedicineName());
                        if (cabMedOpt.isPresent()) {
                            CabinetMedicine cabMed = cabMedOpt.get();
                            if (cabMed.getInventoryUnit() != null && cabMed.getInventoryUnit() == med.getDoseUnit()) {
                                BigDecimal currentQty = cabMed.getQuantity() != null ? cabMed.getQuantity() : BigDecimal.ZERO;
                                BigDecimal requiredQty = med.getDoseQuantity();
                                if (currentQty.compareTo(requiredQty) >= 0) {
                                    cabMed.setQuantity(currentQty.subtract(requiredQty));
                                    cabinetMedicineRepository.save(cabMed);

                                    log.setStockCabinetMedicineId(cabMed.getId());
                                    log.setStockDeductedQuantity(requiredQty);
                                    log.setStockDeductedUnit(med.getDoseUnit());
                                }
                            }
                        }
                    }
                }
            }
        } else {
            log.setTakenTime(null);

            if (oldStatus == MedicationLogStatus.TAKEN) {
                if (log.getStockCabinetMedicineId() != null
                        && log.getStockDeductedQuantity() != null
                        && log.getStockDeductedUnit() != null) {

                    Long cabMedId = log.getStockCabinetMedicineId();
                    CabinetMedicine cabMed = cabinetMedicineRepository.findByIdForUpdate(cabMedId)
                            .orElseThrow(() -> new BadRequestException(
                                    "Không thể hoàn trả thuốc do dữ liệu kho không còn nhất quán"));

                    if (cabMed.getInventoryUnit() == null || cabMed.getInventoryUnit() != log.getStockDeductedUnit()) {
                        throw new BadRequestException(
                                "Không thể hoàn trả thuốc do đơn vị tồn kho không khớp với dữ liệu đã ghi nhận");
                    }

                    BigDecimal currentQty = cabMed.getQuantity() != null ? cabMed.getQuantity() : BigDecimal.ZERO;
                    cabMed.setQuantity(currentQty.add(log.getStockDeductedQuantity()));
                    cabinetMedicineRepository.save(cabMed);

                    log.setStockCabinetMedicineId(null);
                    log.setStockDeductedQuantity(null);
                    log.setStockDeductedUnit(null);
                }
            }
        }

        medicationLogRepository.save(log);

        evictDashboardCache(log.getMedication().getHealthProfile());
    }

    private void validateDose(BigDecimal doseQuantity, MedicineUnit doseUnit) {
        if (doseQuantity == null && doseUnit == null) {
            return;
        }
        if (doseQuantity == null || doseUnit == null) {
            throw new BadRequestException("doseQuantity và doseUnit phải cùng được cung cấp hoặc cùng để trống");
        }
        if (doseQuantity.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("doseQuantity phải lớn hơn 0");
        }
        if (doseQuantity.stripTrailingZeros().scale() > 3) {
            throw new BadRequestException("doseQuantity không được vượt quá 3 chữ số thập phân");
        }
        if (doseQuantity.compareTo(MAX_TYPED_QUANTITY) > 0) {
            throw new BadRequestException("doseQuantity không được vượt quá 999999999.999");
        }
    }

    private void generateLogsForMedication(Medication medication) {
        validateSupportedFrequency(medication.getFrequency());

        if (medication.getFrequency() == MedicationFrequency.AS_NEEDED) {
            return;
        }

        ZoneId zone = BUSINESS_ZONE;
        LocalDate today = LocalDate.now(zone);
        LocalDate currentGenDate;

        int stepDays = getStepDays(medication.getFrequency());

        if (medication.getStartDate().isAfter(today)) {
            currentGenDate = medication.getStartDate();
        } else if (medication.getStartDate().isBefore(today) && stepDays > 0) {
            long daysBetween = java.time.temporal.ChronoUnit.DAYS.between(medication.getStartDate(), today);
            long remainder = daysBetween % stepDays;
            long daysToAdd = remainder == 0 ? daysBetween : daysBetween + (stepDays - remainder);
            currentGenDate = medication.getStartDate().plusDays(daysToAdd);
        } else {
            currentGenDate = today;
        }

        LocalDate horizonBase = medication.getStartDate().isAfter(today) ? medication.getStartDate() : today;
        LocalDate calcEndDate = medication.getEndDate();
        LocalDate maxEndDate = horizonBase.plusDays(OPEN_ENDED_SCHEDULE_HORIZON_DAYS);

        if (calcEndDate == null || calcEndDate.isAfter(maxEndDate)) {
            calcEndDate = maxEndDate;
        }

        List<String> timeSlots = medicationMapper.stringToList(medication.getTimeSlots());
        if (timeSlots == null || timeSlots.isEmpty()) return;

        Instant existingLogsStart = currentGenDate.atStartOfDay(zone).toInstant();
        Instant existingLogsEnd = calcEndDate.plusDays(1).atStartOfDay(zone).toInstant();
        Set<Instant> existingScheduledTimes = new HashSet<>(medicationLogRepository
                .findAllByMedicationIdAndScheduledTimeBetween(medication.getId(), existingLogsStart, existingLogsEnd)
                .stream()
                .map(MedicationLog::getScheduledTime)
                .filter(Objects::nonNull)
                .toList());
        List<MedicationLog> newLogs = new ArrayList<>();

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
                         // Check the preloaded schedule to avoid one query per generated slot.
                         if (!existingScheduledTimes.contains(scheduledTime)) {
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
            case ONCE_DAILY:
            case TWICE_DAILY:
            case THREE_TIMES_DAILY:
            case DAILY:
            default:
                return 1;
        }
    }

    private void validateDates(LocalDate start, LocalDate end) {
        if (start == null) {
            throw new BadRequestException("Ngày bắt đầu không được để trống");
        }
        if (end != null && end.isBefore(start)) {
            throw new BadRequestException("Ngày kết thúc không được trước ngày bắt đầu");
        }
    }

    private void validateTimeSlots(List<String> timeSlots) {
        if (timeSlots == null || timeSlots.isEmpty()) return;
        Set<String> seen = new HashSet<>();
        for (String time : timeSlots) {
            if (time == null || !STRICT_HH_MM_PATTERN.matcher(time.trim()).matches()) {
                throw new BadRequestException("Định dạng giờ không hợp lệ. Vui lòng dùng HH:mm (VD: 08:00)");
            }
            if (!seen.add(time.trim())) {
                throw new BadRequestException("Khung giờ không được chứa giá trị trùng lặp");
            }
        }
    }

    private Integer getFixedFrequencyCount(MedicationFrequency frequency) {
        if (frequency == null) return null;
        switch (frequency) {
            case ONCE_DAILY: return 1;
            case TWICE_DAILY: return 2;
            case THREE_TIMES_DAILY: return 3;
            default: return null;
        }
    }

    private void validateScheduleFields(MedicationFrequency frequency, Integer timesPerDay, List<String> timeSlots) {
        if (frequency != null && frequency != MedicationFrequency.AS_NEEDED) {
            if (timeSlots == null || timeSlots.isEmpty()) {
                throw new BadRequestException("Tần suất " + frequency + " yêu cầu ít nhất một khung giờ");
            }
        }

        if (timesPerDay != null && (timesPerDay < 1 || timesPerDay > 24)) {
            throw new BadRequestException("Số lần uống trong ngày phải từ 1 đến 24");
        }

        if (timesPerDay != null && timeSlots != null && !timeSlots.isEmpty()) {
            if (timesPerDay != timeSlots.size()) {
                throw new BadRequestException("Số lần uống thuốc trong ngày không khớp với số lượng khung giờ");
            }
        }

        Integer expectedCount = getFixedFrequencyCount(frequency);
        if (expectedCount != null) {
            if (timesPerDay != null && !timesPerDay.equals(expectedCount)) {
                throw new BadRequestException("Tần suất " + frequency + " yêu cầu số lần uống trong ngày phải là " + expectedCount);
            }
            if (timeSlots != null && !timeSlots.isEmpty() && timeSlots.size() != expectedCount) {
                throw new BadRequestException("Tần suất " + frequency + " yêu cầu số lượng khung giờ phải là " + expectedCount);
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
    public void deleteMedication(Long medicationId) {
        requirePositiveId(medicationId, "Medication id");
        Medication medication = medicationRepository.findByIdForUpdate(medicationId)
                .orElseThrow(() -> new ResourceNotFoundException("Medication", medicationId));

        familySecurityUtil.checkCanWriteHealthProfile(medication.getHealthProfile().getId());

        // Delete all logs first
        List<MedicationLog> logs = medicationLogRepository.findAllByMedicationId(medicationId);
        medicationLogRepository.deleteAll(logs);

        // Delete medication plan
        medicationRepository.delete(medication);

        evictDashboardCache(medication.getHealthProfile());
    }

    private void validateMedicationTextLengths(String medicineName, String dosage, String notes) {
        validateMaxLength(medicineName, MAX_MEDICINE_NAME_LENGTH,
                "Medicine name must not exceed 200 characters");
        validateMaxLength(dosage, MAX_DOSAGE_LENGTH,
                "Dosage must not exceed 100 characters");
        validateMaxLength(notes, MAX_MEDICATION_NOTE_LENGTH,
                "Notes must not exceed 2000 characters");
    }

    private void validateMaxLength(String value, int maxLength, String message) {
        if (value != null && value.length() > maxLength) {
            throw new BadRequestException(message);
        }
    }

    private void requirePositiveId(Long id, String fieldName) {
        if (id == null || id <= 0) {
            throw new BadRequestException(fieldName + " must be positive");
        }
    }
}

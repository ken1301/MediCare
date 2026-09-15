package com.medicare.backend.features.vaccination.service.impl;

import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import com.medicare.backend.features.vaccination.dto.request.AdministerDoseRequest;
import com.medicare.backend.features.vaccination.dto.request.CreateVaccinationRequest;
import com.medicare.backend.features.vaccination.dto.request.UpdateScheduledDoseRequest;
import com.medicare.backend.features.vaccination.dto.response.VaccinationRecordResponse;
import com.medicare.backend.features.vaccination.entity.VaccinationDose;
import com.medicare.backend.features.vaccination.entity.VaccinationRecord;
import com.medicare.backend.features.vaccination.enums.DoseStatus;
import com.medicare.backend.features.vaccination.mapper.VaccinationMapper;
import com.medicare.backend.features.vaccination.repository.VaccinationDoseRepository;
import com.medicare.backend.features.vaccination.repository.VaccinationRecordRepository;
import com.medicare.backend.features.vaccination.service.VaccinationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.cache.CacheManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class VaccinationServiceImpl implements VaccinationService {

    private static final java.time.ZoneId BUSINESS_ZONE = java.time.ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int BOOSTER_DOSE_NUMBER = 99;
    private static final int MAX_VACCINE_NAME_LENGTH = 200;
    private static final int MAX_LOCATION_LENGTH = 200;
    private static final int MAX_ADMINISTERED_BY_LENGTH = 200;
    private static final int MAX_VACCINATION_NOTE_LENGTH = 2000;

    private final VaccinationRecordRepository vaccinationRecordRepository;
    private final VaccinationDoseRepository vaccinationDoseRepository;
    private final HealthProfileRepository healthProfileRepository;
    private final VaccinationMapper vaccinationMapper;
    private final FamilySecurityUtil familySecurityUtil;
    private final CacheManager cacheManager;

    private void evictDashboardCache(HealthProfile profile) {
        if (profile != null && cacheManager.getCache("dashboard") != null) {
            for (Long familyId : familySecurityUtil.getFamilyIdsForProfile(profile)) {
                cacheManager.getCache("dashboard").evict(familyId);
            }
        }
    }

    @Override
    @Transactional
    public VaccinationRecordResponse createVaccinationPlan(Long profileId, CreateVaccinationRequest request) {
        if (request == null || request.getDate() == null || request.getDoseNumber() == null) {
            throw new BadRequestException("Thông tin mũi tiêm không hợp lệ");
        }
        requirePositiveId(profileId, "Health profile id");
        String vaccineName = normalizeRequiredText(request.getVaccineName(), "Tên vắc xin không được để trống", MAX_VACCINE_NAME_LENGTH);
        if (request.getDoseNumber() <= 0) {
            throw new BadRequestException("Số thứ tự mũi tiêm phải lớn hơn 0");
        }
        if (request.getDoseIntervalDays() != null && request.getDoseIntervalDays() < 1) {
            throw new BadRequestException("Khoảng cách giữa các mũi tiêm phải lớn hơn hoặc bằng 1 ngày");
        }
        validateDoseTextLengths(request.getLocation(), null, request.getNotes());
        DoseStatus targetStatus = parseDoseStatus(request.getStatus());
        familySecurityUtil.checkCanWriteHealthProfile(profileId);

        HealthProfile profile = healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(profileId)
                .orElseThrow(() -> new ResourceNotFoundException("HealthProfile", profileId));

        // 1. Tìm hoặc tạo mới VaccinationRecord theo vaccineName (không phân biệt hoa thường)
        if (targetStatus == DoseStatus.COMPLETED && request.getDate().isAfter(LocalDate.now(BUSINESS_ZONE))) {
            throw new BadRequestException("Ngày tiêm không được ở tương lai");
        }
        if (targetStatus == DoseStatus.PENDING && request.getDate().isBefore(LocalDate.now(BUSINESS_ZONE))) {
            throw new BadRequestException("Ngày dự kiến không được ở quá khứ");
        }

        VaccinationRecord record = vaccinationRecordRepository
                .findByHealthProfileIdAndVaccineNameIgnoreCase(profileId, vaccineName)
                .orElseGet(() -> {
                        VaccinationRecord newRecord = VaccinationRecord.builder()
                            .healthProfile(profile)
                            .vaccineName(vaccineName)
                            .totalDoses(1)
                            .doseIntervalDays(request.getDoseIntervalDays())
                            .notes(normalizeOptionalText(request.getNotes()))
                            .build();
                    return vaccinationRecordRepository.save(newRecord);
                });

        boolean recordUpdated = false;
        if (request.getDoseIntervalDays() != null && !request.getDoseIntervalDays().equals(record.getDoseIntervalDays())) {
            record.setDoseIntervalDays(request.getDoseIntervalDays());
            recordUpdated = true;
        }

        // Cập nhật lại totalDoses trong record nếu doseNumber lớn hơn totalDoses hiện tại (ngoại trừ mũi nhắc lại - booster dose 99)
        if (request.getDoseNumber() != BOOSTER_DOSE_NUMBER && request.getDoseNumber() > record.getTotalDoses()) {
            record.setTotalDoses(request.getDoseNumber());
            recordUpdated = true;
        }

        if (recordUpdated) {
            vaccinationRecordRepository.save(record);
        }

        // 2. Tìm hoặc tạo mới VaccinationDose cho doseNumber của record này
        LocalDate dateAdministered = (targetStatus == DoseStatus.COMPLETED) ? request.getDate() : null;
        LocalDate scheduledDate = request.getDate();

        VaccinationDose dose = vaccinationDoseRepository
                .findByVaccinationRecordIdAndDoseNumber(record.getId(), request.getDoseNumber())
                .orElseGet(() -> VaccinationDose.builder()
                        .vaccinationRecord(record)
                        .doseNumber(request.getDoseNumber())
                        .build());

        if (dose.getStatus() == DoseStatus.COMPLETED) {
            throw new BadRequestException("Mũi tiêm đã hoàn thành và không thể ghi đè từ kế hoạch.");
        }

        dose.setScheduledDate(scheduledDate);
        dose.setDateAdministered(dateAdministered);
        dose.setStatus(targetStatus);
        dose.setLocation(normalizeOptionalText(request.getLocation()));
        dose.setNotes(normalizeOptionalText(request.getNotes()));

        vaccinationDoseRepository.save(dose);

        if (targetStatus == DoseStatus.COMPLETED) {
            rescheduleFutureDoses(record, dose);
        }

        evictDashboardCache(profile);

        // 3. Trả về toàn bộ các mũi tiêm thuộc record này để đồng bộ hóa danh sách UI
        List<VaccinationDose> doses = vaccinationDoseRepository.findAllByVaccinationRecordIdOrderByDoseNumberAsc(record.getId());
        return vaccinationMapper.toRecordResponseWithDoses(record, doses);
    }

    private DoseStatus parseDoseStatus(String rawStatus) {
        if (rawStatus == null || rawStatus.isBlank()) {
            throw new BadRequestException("Trạng thái mũi tiêm không được để trống");
        }
        try {
            return DoseStatus.valueOf(rawStatus.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Trạng thái mũi tiêm không hợp lệ");
        }
    }

    @Override
    @Transactional
    public VaccinationRecordResponse updateScheduledDose(Long doseId, UpdateScheduledDoseRequest request) {
        if (request == null) {
            throw new BadRequestException("Thông tin cập nhật mũi tiêm không được để trống");
        }
        requirePositiveId(doseId, "Vaccination dose id");
        if (request.getScheduledDate() == null) {
            throw new BadRequestException("Ngày dự kiến không được để trống");
        }
        validateDoseTextLengths(request.getLocation(), null, request.getNotes());
        VaccinationDose dose = vaccinationDoseRepository.findByIdForUpdate(doseId)
                .orElseThrow(() -> new ResourceNotFoundException("VaccinationDose", doseId));
        VaccinationRecord record = dose.getVaccinationRecord();
        familySecurityUtil.checkCanWriteHealthProfile(record.getHealthProfile().getId());

        if (dose.getStatus() == DoseStatus.COMPLETED) {
            throw new BadRequestException("Mũi tiêm đã hoàn thành và không thể sửa lịch.");
        }
        if (request.getScheduledDate().isBefore(LocalDate.now(BUSINESS_ZONE))) {
            throw new BadRequestException("Ngày dự kiến không được ở quá khứ");
        }

        dose.setScheduledDate(request.getScheduledDate());
        dose.setLocation(normalizeOptionalText(request.getLocation()));
        dose.setNotes(normalizeOptionalText(request.getNotes()));
        vaccinationDoseRepository.save(dose);

        List<VaccinationDose> updatedDoses = vaccinationDoseRepository
                .findAllByVaccinationRecordIdOrderByDoseNumberAsc(record.getId());
        evictDashboardCache(record.getHealthProfile());
        return vaccinationMapper.toRecordResponseWithDoses(record, updatedDoses);
    }

    @Override
    @Transactional
    public VaccinationRecordResponse administerDose(Long doseId, AdministerDoseRequest request) {
        if (request == null) {
            throw new BadRequestException("Thông tin hoàn thành mũi tiêm không được để trống");
        }
        requirePositiveId(doseId, "Vaccination dose id");
        if (request.getDateAdministered() == null) {
            throw new BadRequestException("Ngày tiêm không được để trống");
        }
        validateDoseTextLengths(request.getLocation(), request.getAdministeredBy(), request.getNotes());
        VaccinationDose currentDose = vaccinationDoseRepository.findByIdForUpdate(doseId)
                .orElseThrow(() -> new ResourceNotFoundException("VaccinationDose", doseId));

        VaccinationRecord record = currentDose.getVaccinationRecord();
        familySecurityUtil.checkCanWriteHealthProfile(record.getHealthProfile().getId());

        if (currentDose.getStatus() == DoseStatus.COMPLETED) {
            throw new BadRequestException("Mũi tiêm này đã được hoàn thành trước đó.");
        }
        if (request.getDateAdministered().isAfter(LocalDate.now(BUSINESS_ZONE))) {
            throw new BadRequestException("Ngày tiêm không được ở tương lai");
        }

        // Cập nhật thông tin tiêm chủng cho mũi hiện tại
        currentDose.setDateAdministered(request.getDateAdministered());
        currentDose.setStatus(DoseStatus.COMPLETED);
        currentDose.setLocation(normalizeOptionalText(request.getLocation()));
        if (request.getAdministeredBy() != null) {
            currentDose.setAdministeredBy(normalizeOptionalText(request.getAdministeredBy()));
        }
        currentDose.setNotes(normalizeOptionalText(request.getNotes()));

        vaccinationDoseRepository.save(currentDose);

        rescheduleFutureDoses(record, currentDose);

        // Trả về dữ liệu mới nhất
        List<VaccinationDose> updatedDoses = vaccinationDoseRepository.findAllByVaccinationRecordIdOrderByDoseNumberAsc(record.getId());

        evictDashboardCache(record.getHealthProfile());

        return vaccinationMapper.toRecordResponseWithDoses(record, updatedDoses);
    }

    private void rescheduleFutureDoses(VaccinationRecord record, VaccinationDose currentDose) {
        // Logic tịnh tiến ngày tiêm (Auto-Rescheduling)
        // Yêu cầu từ Tech Lead: cập nhật lại scheduledDate cho các mũi PENDING tiếp theo
        // Dựa vào dateAdministered của mũi hiện tại và doseIntervalDays
        if (record.getDoseIntervalDays() != null && record.getDoseIntervalDays() > 0 && currentDose.getDateAdministered() != null) {
            List<VaccinationDose> allDoses = vaccinationDoseRepository.findAllByVaccinationRecordIdOrderByDoseNumberAsc(record.getId());

            LocalDate newBaseDate = currentDose.getDateAdministered();
            List<VaccinationDose> futureDosesToUpdate = new ArrayList<>();

            for (VaccinationDose dose : allDoses) {
                // Chỉ tịnh tiến các mũi có số thứ tự lớn hơn mũi vừa tiêm và đang ở trạng thái PENDING
                if (dose.getDoseNumber() > currentDose.getDoseNumber()
                        && dose.getDoseNumber() != BOOSTER_DOSE_NUMBER
                        && dose.getStatus() == DoseStatus.PENDING) {

                    // Khoảng cách từ mũi hiện tại (currentDose) đến mũi tương lai (dose)
                    // Công thức: mũi n cách mũi hiện tại k khoảng (k = doseNumber - currentDoseNumber)
                    int distanceMultiplier = dose.getDoseNumber() - currentDose.getDoseNumber();
                    long daysToAdd = (long) record.getDoseIntervalDays() * distanceMultiplier;

                    LocalDate newScheduledDate = newBaseDate.plusDays(daysToAdd);

                    log.info("Tịnh tiến lịch tiêm cho các mũi PENDING tiếp theo");

                    dose.setScheduledDate(newScheduledDate);
                    futureDosesToUpdate.add(dose);
                }
            }

            if (!futureDosesToUpdate.isEmpty()) {
                vaccinationDoseRepository.saveAll(futureDosesToUpdate);
            }
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<VaccinationRecordResponse> getVaccinationHistory(Long profileId) {
        familySecurityUtil.checkCanReadHealthProfile(profileId);

        List<VaccinationRecord> records = vaccinationRecordRepository.findAllByHealthProfileId(profileId);

        return mapRecordsWithDoses(records);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<VaccinationRecordResponse> getVaccinationHistoryPage(Long profileId, Pageable pageable) {
        familySecurityUtil.checkCanReadHealthProfile(profileId);
        Page<VaccinationRecord> page = vaccinationRecordRepository
                .findPageByHealthProfileIdOrderByCreatedAtAscIdAsc(profileId, pageable);
        List<VaccinationRecordResponse> content = mapRecordsWithDoses(page.getContent());
        return PageResponse.<VaccinationRecordResponse>builder()
                .content(content)
                .page(page.getNumber())
                .size(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .last(page.isLast())
                .build();
    }

    private void validateDoseTextLengths(String location, String administeredBy, String notes) {
        validateMaxLength(location, MAX_LOCATION_LENGTH, "Địa điểm tiêm không được vượt quá 200 ký tự");
        validateMaxLength(administeredBy, MAX_ADMINISTERED_BY_LENGTH, "Người thực hiện tiêm không được vượt quá 200 ký tự");
        validateMaxLength(notes, MAX_VACCINATION_NOTE_LENGTH, "Ghi chú không được vượt quá 2000 ký tự");
    }

    private String normalizeRequiredText(String value, String message, int maxLength) {
        String normalized = normalizeOptionalText(value);
        if (normalized == null) {
            throw new BadRequestException(message);
        }
        validateMaxLength(normalized, maxLength, "Tên vắc xin không được vượt quá 200 ký tự");
        return normalized;
    }

    private String normalizeOptionalText(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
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

    private List<VaccinationRecordResponse> mapRecordsWithDoses(List<VaccinationRecord> records) {

        if (records.isEmpty()) {
            return List.of();
        }

        List<Long> recordIds = records.stream()
                .map(VaccinationRecord::getId)
                .toList();
        Map<Long, List<VaccinationDose>> dosesByRecordId = vaccinationDoseRepository
                .findAllByVaccinationRecordIdInOrderByRecordIdAndDoseNumber(recordIds)
                .stream()
                .collect(Collectors.groupingBy(
                        dose -> dose.getVaccinationRecord().getId(),
                        HashMap::new,
                        Collectors.toList()));

        return records.stream()
                .map(record -> vaccinationMapper.toRecordResponseWithDoses(
                        record,
                        dosesByRecordId.getOrDefault(record.getId(), List.of())))
                .collect(Collectors.toList());
    }
}

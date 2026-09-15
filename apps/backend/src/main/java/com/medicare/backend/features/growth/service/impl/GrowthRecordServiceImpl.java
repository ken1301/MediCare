package com.medicare.backend.features.growth.service.impl;

import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.family.entity.Family;
import com.medicare.backend.features.family.entity.FamilyMember;
import com.medicare.backend.features.family.repository.FamilyMemberRepository;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.growth.dto.request.GrowthRecordCreateRequest;
import com.medicare.backend.features.growth.dto.response.GrowthChartResponse;
import com.medicare.backend.features.growth.dto.response.GrowthRecordResponse;
import com.medicare.backend.features.growth.entity.GrowthRecord;
import com.medicare.backend.features.growth.mapper.GrowthMapper;
import com.medicare.backend.features.growth.repository.GrowthRecordRepository;
import com.medicare.backend.features.growth.service.GrowthRecordService;
import com.medicare.backend.features.growth.service.WhoGrowthCalculatorService;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import com.medicare.backend.features.notification.enums.NotificationType;
import com.medicare.backend.features.notification.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.Period;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class GrowthRecordServiceImpl implements GrowthRecordService {

    public static final int MAX_PAGE_SIZE = 100;
    private static final BigDecimal MIN_WEIGHT_KG = new BigDecimal("1.0");
    private static final BigDecimal MAX_WEIGHT_KG = new BigDecimal("150.0");
    private static final BigDecimal MIN_HEIGHT_CM = new BigDecimal("30.0");
    private static final BigDecimal MAX_HEIGHT_CM = new BigDecimal("250.0");
    private static final BigDecimal MIN_HEAD_CIRCUMFERENCE_CM = new BigDecimal("20.0");
    private static final BigDecimal MAX_HEAD_CIRCUMFERENCE_CM = new BigDecimal("70.0");
    private static final int MAX_NOTES_LENGTH = 2000;

    private static final java.time.ZoneId BUSINESS_ZONE = java.time.ZoneId.of("Asia/Ho_Chi_Minh");

    private final GrowthRecordRepository growthRecordRepository;
    private final HealthProfileRepository healthProfileRepository;
    private final GrowthMapper growthMapper;
    private final WhoGrowthCalculatorService whoGrowthCalculatorService;
    private final NotificationService notificationService;
    private final FamilyMemberRepository familyMemberRepository;
    private final FamilySecurityUtil familySecurityUtil;

    @Override
    @Transactional
    public GrowthRecordResponse addRecord(Long profileId, GrowthRecordCreateRequest request) {
        if (request == null) {
            throw new BadRequestException("Growth record request is required");
        }
        requirePositiveProfileId(profileId);
        validateMeasurementInputs(request);

        familySecurityUtil.checkCanWriteHealthProfile(profileId);

        HealthProfile profile = healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(profileId)
                .orElseThrow(() -> new ResourceNotFoundException("HealthProfile", "id", profileId.toString()));

        if (request.getRecordDate() == null) {
            throw new BadRequestException("Vui lòng nhập ngày ghi nhận");
        }
        if (profile.getDateOfBirth() == null) {
            throw new BadRequestException("Vui lòng cập nhật ngày sinh trong hồ sơ trước khi ghi nhận chỉ số tăng trưởng");
        }
        if (request.getRecordDate().isAfter(LocalDate.now(BUSINESS_ZONE))) {
            throw new BadRequestException("Ngày ghi nhận không được ở tương lai");
        }
        if (request.getRecordDate().isBefore(profile.getDateOfBirth())) {
            throw new BadRequestException("Ngày ghi nhận không được trước ngày sinh");
        }

        Optional<GrowthRecord> existingOpt = growthRecordRepository
                .findByHealthProfileIdAndRecordDate(profileId, request.getRecordDate());
        boolean isNew = existingOpt.isEmpty();

        GrowthRecord record = existingOpt.orElseGet(() -> GrowthRecord.builder()
                .healthProfile(profile)
                .recordDate(request.getRecordDate())
                .build());

        BigDecimal prevWeight = isNew ? null : record.getWeightKg();
        BigDecimal prevHeight = isNew ? null : record.getHeightCm();
        BigDecimal prevHeadCircumference = isNew ? null : record.getHeadCircumferenceCm();

        if (request.getWeightKg() != null) record.setWeightKg(request.getWeightKg());
        if (request.getHeightCm() != null) record.setHeightCm(request.getHeightCm());
        if (request.getHeadCircumferenceCm() != null) record.setHeadCircumferenceCm(request.getHeadCircumferenceCm());
        if (request.getNotes() != null) record.setNotes(request.getNotes());

        boolean measurementsChanged = !isNew && (
                hasChanged(prevWeight, record.getWeightKg())
                || hasChanged(prevHeight, record.getHeightCm())
                || hasChanged(prevHeadCircumference, record.getHeadCircumferenceCm())
        );

        if (record.getWeightKg() != null && record.getHeightCm() != null
                && record.getHeightCm().compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal heightM = record.getHeightCm().divide(new BigDecimal("100"), 4, RoundingMode.HALF_UP);
            record.setBmi(record.getWeightKg().divide(heightM.multiply(heightM), 1, RoundingMode.HALF_UP));
        } else {
            record.setBmi(null);
        }

        GrowthRecord savedRecord = growthRecordRepository.save(record);

        GrowthRecordResponse response = enrichWithPercentilesAndAnomalies(savedRecord, profile);

        if ((isNew || measurementsChanged) && Boolean.TRUE.equals(response.getIsAnomalous())) {
            sendAnomalyNotification(profile, savedRecord.getId(), response);
        }

        return response;
    }

    @Override
    @Transactional(readOnly = true)
    public List<GrowthRecordResponse> getGrowthRecords(Long profileId) {
        requirePositiveProfileId(profileId);

        HealthProfile profile = familySecurityUtil.checkCanReadHealthProfile(profileId);

        return growthRecordRepository.findByHealthProfileIdOrderByRecordDateDescIdDesc(profileId)
                .stream()
                .map(record -> enrichWithPercentilesAndAnomalies(record, profile))
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<GrowthRecordResponse> getGrowthRecords(Long profileId, int page, int size) {
        return getGrowthRecordsPage(profileId, page, size).getContent();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<GrowthRecordResponse> getGrowthRecordsPage(Long profileId, int page, int size) {
        requirePositiveProfileId(profileId);

        if (page < 0) {
            throw new BadRequestException("Số trang không được âm");
        }
        if (size < 1) {
            throw new BadRequestException("Kích thước trang phải lớn hơn 0");
        }
        if (size > MAX_PAGE_SIZE) {
            throw new BadRequestException("Kích thước trang không được vượt quá " + MAX_PAGE_SIZE);
        }

        HealthProfile profile = familySecurityUtil.checkCanReadHealthProfile(profileId);

        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "recordDate").and(Sort.by(Sort.Direction.DESC, "id")));

        return PageResponse.of(growthRecordRepository.findByHealthProfileIdOrderByRecordDateDescIdDesc(profileId, pageable)
                .map(record -> enrichWithPercentilesAndAnomalies(record, profile)));
    }

    @Override
    @Transactional(readOnly = true)
    public List<GrowthChartResponse> getGrowthChartData(Long profileId) {
        requirePositiveProfileId(profileId);

        HealthProfile profile = familySecurityUtil.checkCanReadHealthProfile(profileId);

        return growthRecordRepository.findByHealthProfileIdOrderByRecordDateAscIdAsc(profileId)
                .stream()
                .map(record -> toGrowthChartResponse(record, profile))
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<GrowthChartResponse> getGrowthChartDataPage(Long profileId, int page, int size) {
        requirePositiveProfileId(profileId);

        if (page < 0) {
            throw new BadRequestException("Số trang không được âm");
        }
        if (size < 1) {
            throw new BadRequestException("Kích thước trang phải lớn hơn 0");
        }
        if (size > MAX_PAGE_SIZE) {
            throw new BadRequestException("Kích thước trang không được vượt quá " + MAX_PAGE_SIZE);
        }

        HealthProfile profile = familySecurityUtil.checkCanReadHealthProfile(profileId);
        Pageable pageable = PageRequest.of(page, size,
                Sort.by(Sort.Direction.ASC, "recordDate")
                        .and(Sort.by(Sort.Direction.ASC, "id")));

        return PageResponse.of(growthRecordRepository
                .findByHealthProfileIdOrderByRecordDateAscIdAsc(profileId, pageable)
                .map(record -> toGrowthChartResponse(record, profile)));
    }

    private GrowthChartResponse toGrowthChartResponse(GrowthRecord record, HealthProfile profile) {
        GrowthRecordResponse enriched = enrichWithPercentilesAndAnomalies(record, profile);
        return GrowthChartResponse.builder()
                .recordDate(record.getRecordDate())
                .weightKg(record.getWeightKg())
                .heightCm(record.getHeightCm())
                .bmi(record.getBmi())
                .weightPercentile(enriched.getWeightPercentile())
                .heightPercentile(enriched.getHeightPercentile())
                .bmiPercentile(enriched.getBmiPercentile())
                .build();
    }

    private void requirePositiveProfileId(Long profileId) {
        if (profileId == null || profileId <= 0) {
            throw new BadRequestException("Profile id must be a positive number");
        }
    }

    private void validateMeasurementInputs(GrowthRecordCreateRequest request) {
        validateMeasurement("Cân nặng", request.getWeightKg(), MIN_WEIGHT_KG, MAX_WEIGHT_KG, 2);
        validateMeasurement("Chiều cao", request.getHeightCm(), MIN_HEIGHT_CM, MAX_HEIGHT_CM, 1);
        validateMeasurement("Vòng đầu", request.getHeadCircumferenceCm(), MIN_HEAD_CIRCUMFERENCE_CM,
                MAX_HEAD_CIRCUMFERENCE_CM, 1);

        if (request.getNotes() != null && request.getNotes().length() > MAX_NOTES_LENGTH) {
            throw new BadRequestException("Ghi chú không được vượt quá " + MAX_NOTES_LENGTH + " ký tự");
        }
    }

    private void validateMeasurement(String label, BigDecimal value, BigDecimal minimum,
                                    BigDecimal maximum, int maxScale) {
        if (value == null) {
            return;
        }
        if (value.compareTo(minimum) < 0 || value.compareTo(maximum) > 0) {
            throw new BadRequestException(label + " nằm ngoài khoảng cho phép");
        }
        if (value.scale() > maxScale) {
            throw new BadRequestException(label + " chỉ được tối đa " + maxScale + " chữ số thập phân");
        }
    }

    private GrowthRecordResponse enrichWithPercentilesAndAnomalies(GrowthRecord record, HealthProfile profile) {
        GrowthRecordResponse response = growthMapper.toResponse(record);

        boolean isAnomalous = false;

        if (profile.getDateOfBirth() == null) {
            response.setIsAnomalous(false);
            return response;
        }

        Period age = Period.between(profile.getDateOfBirth(), record.getRecordDate());
        int ageMonths = age.getYears() * 12 + age.getMonths();
        if (ageMonths < 0) {
            response.setIsAnomalous(false);
            return response;
        }

        if (ageMonths <= 60) {
            // Weight Percentile (0-5 years)
            if (record.getWeightKg() != null) {
                WhoGrowthCalculatorService.LmsParameter wfaParam = whoGrowthCalculatorService.getWfaParameter(ageMonths, profile.getGender());
                if (wfaParam != null) {
                    double z = whoGrowthCalculatorService.calculateZScore(record.getWeightKg().doubleValue(), wfaParam);
                    double pct = whoGrowthCalculatorService.calculatePercentile(z);
                    response.setWeightPercentile(Math.round(pct * 10.0) / 10.0);
                    if (pct < 3.0 || pct > 97.0) isAnomalous = true;
                }
            }

            // Height Percentile (0-5 years)
            if (record.getHeightCm() != null) {
                WhoGrowthCalculatorService.LmsParameter lhfaParam = whoGrowthCalculatorService.getLhfaParameter(ageMonths, profile.getGender());
                if (lhfaParam != null) {
                    double z = whoGrowthCalculatorService.calculateZScore(record.getHeightCm().doubleValue(), lhfaParam);
                    double pct = whoGrowthCalculatorService.calculatePercentile(z);
                    response.setHeightPercentile(Math.round(pct * 10.0) / 10.0);
                    if (pct < 3.0 || pct > 97.0) isAnomalous = true;
                }
            }
        } else if (ageMonths >= 61 && ageMonths <= 228) {
            // BMI Percentile for 5-19 years
            if (record.getBmi() != null) {
                WhoGrowthCalculatorService.LmsParameter bmiParam = whoGrowthCalculatorService.getBmiParameter(ageMonths, profile.getGender());
                if (bmiParam != null) {
                    double z = whoGrowthCalculatorService.calculateZScore(record.getBmi().doubleValue(), bmiParam);
                    double pct = whoGrowthCalculatorService.calculatePercentile(z);
                    response.setBmiPercentile(Math.round(pct * 10.0) / 10.0);
                    if (pct < 3.0 || pct > 97.0) isAnomalous = true;
                }
            }

            // Height Percentile for 5-19 years
            if (record.getHeightCm() != null) {
                WhoGrowthCalculatorService.LmsParameter lhfaParam = whoGrowthCalculatorService.getLhfaParameter(ageMonths, profile.getGender());
                if (lhfaParam != null) {
                    double z = whoGrowthCalculatorService.calculateZScore(record.getHeightCm().doubleValue(), lhfaParam);
                    double pct = whoGrowthCalculatorService.calculatePercentile(z);
                    response.setHeightPercentile(Math.round(pct * 10.0) / 10.0);
                    if (pct < 3.0 || pct > 97.0) isAnomalous = true;
                }
            }
        }

        response.setIsAnomalous(isAnomalous);
        return response;
    }

    private void sendAnomalyNotification(HealthProfile profile, Long recordId, GrowthRecordResponse response) {
        String title = "Cảnh báo chỉ số tăng trưởng";
        StringBuilder message = new StringBuilder(String.format("Chỉ số tăng trưởng của %s cần lưu ý:", profile.getFullName()));

        if (response.getWeightPercentile() != null) {
            if (response.getWeightPercentile() < 3.0) message.append(" Cân nặng quá thấp (<3%).");
            else if (response.getWeightPercentile() > 97.0) message.append(" Cân nặng quá cao (>97%).");
        }

        if (response.getBmiPercentile() != null) {
            if (response.getBmiPercentile() < 3.0) message.append(" BMI quá thấp (<3%).");
            else if (response.getBmiPercentile() > 97.0) message.append(" BMI quá cao (>97%).");
        }

        if (response.getHeightPercentile() != null) {
            if (response.getHeightPercentile() < 3.0) message.append(" Chiều cao quá thấp (<3%).");
            else if (response.getHeightPercentile() > 97.0) message.append(" Chiều cao quá cao (>97%).");
        }

        Family family = profile.getFamily();
        if (family != null) {
            List<User> targetUsers = familyMemberRepository.findAllByFamilyIdWithUser(family.getId())
                    .stream().map(FamilyMember::getUser).toList();
            notificationService.createNotificationForUsers(targetUsers, title, message.toString(), NotificationType.GROWTH, "GROWTH_RECORD", recordId);
        } else if (profile.getUser() != null) {
            notificationService.createNotificationForUser(profile.getUser(), title, message.toString(), NotificationType.GROWTH, "GROWTH_RECORD", recordId);
        }
    }

    private boolean hasChanged(BigDecimal prev, BigDecimal current) {
        if (prev == null && current == null) return false;
        if (prev == null || current == null) return true;
        return prev.compareTo(current) != 0;
    }
}

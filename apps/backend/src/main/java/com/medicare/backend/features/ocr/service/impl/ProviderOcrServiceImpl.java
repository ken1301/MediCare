package com.medicare.backend.features.ocr.service.impl;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.UpstreamServiceException;
import com.medicare.backend.features.ai.AiGatewayClient;
import com.medicare.backend.features.ai.AiQuotaService;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.medication.enums.MedicationFrequency;
import com.medicare.backend.features.ocr.dto.request.ParseOcrRequest;
import com.medicare.backend.features.ocr.dto.response.ParsedMedicationDto;
import com.medicare.backend.features.ocr.dto.response.StructuredOcrMedicationItemDto;
import com.medicare.backend.features.ocr.dto.response.StructuredOcrMedicationPayloadDto;
import com.medicare.backend.features.ocr.service.OcrService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;

@Service
public class ProviderOcrServiceImpl implements OcrService {

    private final AiGatewayClient aiGatewayClient;
    private final FamilySecurityUtil familySecurityUtil;
    private final AiQuotaService aiQuotaService;

    @Autowired
    public ProviderOcrServiceImpl(
            AiGatewayClient aiGatewayClient,
            FamilySecurityUtil familySecurityUtil,
            AiQuotaService aiQuotaService
    ) {
        this.aiGatewayClient = aiGatewayClient;
        this.familySecurityUtil = familySecurityUtil;
        this.aiQuotaService = aiQuotaService;
    }

    @Override
    public List<ParsedMedicationDto> parseRawTextToMedications(ParseOcrRequest request) {
        if (request == null || !Boolean.TRUE.equals(request.getConsentGiven())) {
            throw BadRequestException.internal("Bạn phải đồng ý cho phép xử lý dữ liệu y tế bằng AI");
        }
        User currentUser = familySecurityUtil.getCurrentUser();
        aiQuotaService.checkQuota(currentUser.getId(), AiQuotaService.OPERATION_OCR);
        StructuredOcrMedicationPayloadDto payload = aiGatewayClient.parseMedicine(request.getRawText());
        if (payload == null || payload.getMedications() == null) {
            throw new UpstreamServiceException("Dịch vụ OCR trả về dữ liệu không hợp lệ.");
        }
        return payload.getMedications().stream()
                .map(item -> {
                    if (item == null) {
                        throw new UpstreamServiceException("Dịch vụ OCR trả về thuốc không hợp lệ.");
                    }
                    return toParsedMedication(item);
                })
                .toList();
    }

    private ParsedMedicationDto toParsedMedication(StructuredOcrMedicationItemDto item) {
        FrequencyMapping frequency = mapFrequency(item.getFrequency());
        return ParsedMedicationDto.builder()
                .medicineName(joinName(item.getName(), item.getStrength()))
                .unit(translateForm(item.getForm()))
                .dosage(item.getDoseInstruction())
                .totalQuantity(item.getTotalQuantity())
                .frequency(frequency.frequency())
                .frequencySource(normalizeFrequencySource(item.getFrequency()))
                .frequencyRequiresReview(frequency.requiresReview())
                .timesPerDay(frequency.timesPerDay())
                .durationDays(item.getDurationDays())
                .notes(buildNotes(item))
                .build();
    }

    private String translateForm(String form) {
        if (form == null) return "Viên";
        return switch (form.toLowerCase(Locale.ROOT)) {
            case "tablet" -> "Viên";
            case "capsule" -> "Viên nang";
            case "syrup" -> "Siro";
            case "drop" -> "Giọt";
            default -> "Viên";
        };
    }

    private String joinName(String name, String strength) {
        String normalizedName = name == null || name.isBlank() ? null : name.trim();
        String normalizedStrength = strength == null || strength.isBlank() ? null : strength.trim();
        if (normalizedName == null) {
            return normalizedStrength;
        }
        if (normalizedStrength == null) {
            return normalizedName;
        }
        return normalizedName + " " + normalizedStrength;
    }

    private FrequencyMapping mapFrequency(String frequency) {
        if (frequency == null || frequency.isBlank()) {
            return new FrequencyMapping(MedicationFrequency.CUSTOM, null, true);
        }
        String normalized = frequency.trim().toUpperCase(Locale.ROOT)
                .replace('-', '_')
                .replace(' ', '_');
        return switch (normalized) {
            case "ONCE_DAILY", "ONCE_A_DAY", "1_TIME_DAILY", "1X_DAILY" ->
                    new FrequencyMapping(MedicationFrequency.ONCE_DAILY, 1, false);
            case "TWICE_DAILY", "TWO_TIMES_DAILY", "2_TIMES_DAILY", "2X_DAILY" ->
                    new FrequencyMapping(MedicationFrequency.TWICE_DAILY, 2, false);
            case "THREE_TIMES_DAILY", "3_TIMES_DAILY", "3X_DAILY" ->
                    new FrequencyMapping(MedicationFrequency.THREE_TIMES_DAILY, 3, false);
            case "DAILY", "EVERY_DAY" ->
                    new FrequencyMapping(MedicationFrequency.DAILY, 1, false);
            case "WEEKLY" ->
                    new FrequencyMapping(MedicationFrequency.WEEKLY, 1, false);
            case "EVERY_OTHER_DAY" ->
                    new FrequencyMapping(MedicationFrequency.EVERY_OTHER_DAY, 1, false);
            case "AS_NEEDED", "PRN" ->
                    new FrequencyMapping(MedicationFrequency.AS_NEEDED, null, false);
            default -> new FrequencyMapping(MedicationFrequency.CUSTOM, null, true);
        };
    }

    private String normalizeFrequencySource(String frequency) {
        return frequency == null || frequency.isBlank() ? null : frequency.trim();
    }

    private String buildNotes(StructuredOcrMedicationItemDto item) {
        StringBuilder notes = new StringBuilder();
        if (item.getRoute() != null && !item.getRoute().isBlank() && !"unknown".equalsIgnoreCase(item.getRoute())) {
            notes.append("Đường dùng: ").append(item.getRoute()).append(".");
        }
        if (item.getConfidence() != null) {
            if (!notes.isEmpty()) {
                notes.append(" ");
            }
            notes.append("Độ tin cậy OCR: ").append(Math.round(item.getConfidence() * 100)).append("%.");
        }
        if (item.getWarnings() != null && !item.getWarnings().isEmpty()) {
            if (!notes.isEmpty()) {
                notes.append(" ");
            }
            notes.append("Cần kiểm tra: ").append(String.join("; ", item.getWarnings()));
        }
        return notes.isEmpty() ? null : notes.toString();
    }

    private record FrequencyMapping(
            MedicationFrequency frequency,
            Integer timesPerDay,
            boolean requiresReview
    ) {
    }
}

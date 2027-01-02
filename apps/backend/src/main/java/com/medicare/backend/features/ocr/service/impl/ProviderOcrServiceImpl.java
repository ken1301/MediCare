package com.medicare.backend.features.ocr.service.impl;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.DuplicateResourceException;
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
import com.medicare.backend.features.aichat.entity.AiChatIdempotencyRecord;
import com.medicare.backend.features.aichat.repository.AiChatIdempotencyRecordRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.medicare.backend.features.ocr.service.OcrService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

@Service
public class ProviderOcrServiceImpl implements OcrService {

    private static final String OCR_IDEMPOTENCY_NAMESPACE = "ocr:";
    private static final Duration IDEMPOTENCY_RETENTION = Duration.ofHours(24);

    private final AiGatewayClient aiGatewayClient;
    private final FamilySecurityUtil familySecurityUtil;
    private final AiQuotaService aiQuotaService;
    private final AiChatIdempotencyRecordRepository idempotencyRecordRepository;
    private final ObjectMapper objectMapper;

    @Autowired
    public ProviderOcrServiceImpl(
            AiGatewayClient aiGatewayClient,
            FamilySecurityUtil familySecurityUtil,
            AiQuotaService aiQuotaService,
            AiChatIdempotencyRecordRepository idempotencyRecordRepository,
            ObjectMapper objectMapper
    ) {
        this.aiGatewayClient = aiGatewayClient;
        this.familySecurityUtil = familySecurityUtil;
        this.aiQuotaService = aiQuotaService;
        this.idempotencyRecordRepository = idempotencyRecordRepository;
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
    }

    public ProviderOcrServiceImpl(
            AiGatewayClient aiGatewayClient,
            FamilySecurityUtil familySecurityUtil,
            AiQuotaService aiQuotaService
    ) {
        this(aiGatewayClient, familySecurityUtil, aiQuotaService, null, new ObjectMapper());
    }

    @Override
    public List<ParsedMedicationDto> parseRawTextToMedications(ParseOcrRequest request) {
        return parseRawTextToMedications(request, null);
    }

    @Override
    public List<ParsedMedicationDto> parseRawTextToMedications(ParseOcrRequest request, String idempotencyKey) {
        if (request == null || !Boolean.TRUE.equals(request.getConsentGiven())) {
            throw BadRequestException.internal("Bạn phải đồng ý cho phép xử lý dữ liệu y tế bằng AI");
        }
        if (request.getRawText() == null || request.getRawText().trim().isEmpty()) {
            throw BadRequestException.internal("Văn bản OCR không được để trống");
        }
        User currentUser = familySecurityUtil.getCurrentUser();

        if (idempotencyKey == null || idempotencyRecordRepository == null) {
            return processUnkeyedOcr(currentUser, request);
        }

        String trimmedKey = idempotencyKey.trim();
        if (trimmedKey.isEmpty() || trimmedKey.length() > 128) {
            throw BadRequestException.internal("X-Idempotency-Key must be non-blank and at most 128 characters");
        }

        String keyHash = sha256Hex(OCR_IDEMPOTENCY_NAMESPACE + trimmedKey);
        String requestHash = sha256Hex(request.getRawText() == null ? "" : request.getRawText());

        Optional<AiChatIdempotencyRecord> existingOpt =
                idempotencyRecordRepository.findByUserIdAndKeyHash(currentUser.getId(), keyHash);
        if (existingOpt.isPresent()) {
            Optional<List<ParsedMedicationDto>> cachedResponse = evaluateRecord(existingOpt.get(), requestHash);
            if (cachedResponse.isPresent()) {
                return cachedResponse.get();
            }
        }

        AiChatIdempotencyRecord claim;
        try {
            claim = idempotencyRecordRepository.saveAndFlush(AiChatIdempotencyRecord.builder()
                    .user(currentUser)
                    .keyHash(keyHash)
                    .requestHash(requestHash)
                    .status("IN_PROGRESS")
                    .expiresAt(Instant.now().plus(IDEMPOTENCY_RETENTION))
                    .build());
        } catch (org.springframework.dao.DataIntegrityViolationException ex) {
            Optional<AiChatIdempotencyRecord> racedOpt =
                    idempotencyRecordRepository.findByUserIdAndKeyHash(currentUser.getId(), keyHash);
            if (racedOpt.isPresent()) {
                Optional<List<ParsedMedicationDto>> racedResponse = evaluateRecord(racedOpt.get(), requestHash);
                if (racedResponse.isPresent()) {
                    return racedResponse.get();
                }
            }
            throw ex;
        }

        try {
            List<ParsedMedicationDto> response = processUnkeyedOcr(currentUser, request);
            try {
                claim.setResponseJson(objectMapper.writeValueAsString(response));
            } catch (com.fasterxml.jackson.core.JsonProcessingException serializationException) {
                throw new UpstreamServiceException("Không thể lưu kết quả OCR.", serializationException);
            }
            claim.setStatus("COMPLETED");
            idempotencyRecordRepository.save(claim);
            return response;
        } catch (Exception ex) {
            try {
                idempotencyRecordRepository.delete(claim);
                idempotencyRecordRepository.flush();
            } catch (Exception ignored) {
            }
            throw ex;
        }
    }

    private List<ParsedMedicationDto> processUnkeyedOcr(User currentUser, ParseOcrRequest request) {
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

    private Optional<List<ParsedMedicationDto>> evaluateRecord(
            AiChatIdempotencyRecord record,
            String requestHash
    ) {
        if (record.getExpiresAt() != null && !record.getExpiresAt().isAfter(Instant.now())) {
            idempotencyRecordRepository.delete(record);
            idempotencyRecordRepository.flush();
            return Optional.empty();
        }
        if ("COMPLETED".equals(record.getStatus())) {
            if (!requestHash.equals(record.getRequestHash())) {
                throw BadRequestException.internal("Payload hash mismatch for idempotency key");
            }
            try {
                return Optional.of(objectMapper.readValue(
                        record.getResponseJson(),
                        new TypeReference<List<ParsedMedicationDto>>() { }
                ));
            } catch (Exception ex) {
                throw new UpstreamServiceException("Dữ liệu OCR đã lưu không hợp lệ.", ex);
            }
        }
        if ("IN_PROGRESS".equals(record.getStatus())) {
            throw new DuplicateResourceException("Yêu cầu đang được xử lý, vui lòng thử lại sau.");
        }
        return Optional.empty();
    }

    private String sha256Hex(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte item : digest) {
                hex.append(String.format("%02x", item));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    private ParsedMedicationDto toParsedMedication(StructuredOcrMedicationItemDto item) {
        FrequencyMapping frequency = mapFrequency(item);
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
        if (normalizedStrength == null || hasStrength(normalizedName, normalizedStrength)) {
            return normalizedName;
        }
        return normalizedName + " " + normalizedStrength;
    }

    /** "Oresol 245" with strength "245", or "250mg" against "250 mg". */
    private boolean hasStrength(String name, String strength) {
        return Pattern.compile("(?<![\\d.,])" + Pattern.quote(joinUnit(strength)) + "(?![.,]?\\d)")
                .matcher(joinUnit(name))
                .find();
    }

    private String joinUnit(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("(?<=\\d)\\s+(?=[^\\d\\s])", "");
    }

    private String translateRoute(String route) {
        if (route == null) return null;
        return switch (route.toLowerCase(Locale.ROOT)) {
            case "oral" -> "uống";
            case "topical" -> "dùng ngoài";
            case "inhaled" -> "hít";
            default -> null;
        };
    }

    /** The dose often says when to take it ("Uống 1 viên trước ăn sáng") while the frequency stays empty. */
    private FrequencyMapping mapFrequency(StructuredOcrMedicationItemDto item) {
        if (normalizeFrequencySource(item.getFrequency()) == null && item.getDoseInstruction() != null) {
            Optional<VietnameseFrequency> inDose = VietnameseFrequency.read(item.getDoseInstruction())
                    .filter(read -> !read.asNeeded());
            if (inDose.isPresent()) {
                return mapVietnamese(inDose.get());
            }
        }
        return mapFrequency(item.getFrequency());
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
            default -> VietnameseFrequency.read(frequency)
                    .map(this::mapVietnamese)
                    .orElseGet(() -> new FrequencyMapping(MedicationFrequency.CUSTOM, null, true));
        };
    }

    private FrequencyMapping mapVietnamese(VietnameseFrequency read) {
        if (read.asNeeded()) {
            return new FrequencyMapping(MedicationFrequency.AS_NEEDED, null, false);
        }
        MedicationFrequency frequency = switch (read.timesPerDay()) {
            case 1 -> MedicationFrequency.ONCE_DAILY;
            case 2 -> MedicationFrequency.TWICE_DAILY;
            case 3 -> MedicationFrequency.THREE_TIMES_DAILY;
            default -> MedicationFrequency.CUSTOM;
        };
        return new FrequencyMapping(frequency, read.timesPerDay(), false);
    }

    private String normalizeFrequencySource(String frequency) {
        return frequency == null || frequency.isBlank() ? null : frequency.trim();
    }

    private String buildNotes(StructuredOcrMedicationItemDto item) {
        List<String> notes = new ArrayList<>();
        String route = translateRoute(item.getRoute());
        if (route != null) {
            notes.add("Đường dùng: " + route + ".");
        }
        List<String> warnings = item.getWarnings() == null ? List.of() : item.getWarnings().stream()
                .filter(warning -> warning != null && !warning.isBlank())
                .map(warning -> warning.trim().replaceAll("[.;]+$", ""))
                .toList();
        if (!warnings.isEmpty()) {
            notes.add("Cần kiểm tra: " + String.join("; ", warnings) + ".");
        }
        return notes.isEmpty() ? null : String.join(" ", notes);
    }

    private record FrequencyMapping(
            MedicationFrequency frequency,
            Integer timesPerDay,
            boolean requiresReview
    ) {
    }
}

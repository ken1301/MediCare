package com.medicare.backend.features.cabinet.service.impl;

import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.DuplicateResourceException;
import com.medicare.backend.core.exception.UpstreamServiceException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.cabinet.dto.request.CabinetCreateRequest;
import com.medicare.backend.features.cabinet.dto.request.CabinetMedicineRequest;
import com.medicare.backend.features.cabinet.dto.request.CabinetMedicineUpdateRequest;
import com.medicare.backend.features.cabinet.dto.response.CabinetMedicineResponse;
import com.medicare.backend.features.cabinet.dto.response.MedicineCabinetResponse;
import com.medicare.backend.features.cabinet.entity.CabinetMedicine;
import com.medicare.backend.features.cabinet.entity.CabinetMedicineIdempotencyRecord;
import com.medicare.backend.features.cabinet.entity.MedicineCabinet;
import com.medicare.backend.features.cabinet.mapper.CabinetMapper;
import com.medicare.backend.features.cabinet.repository.CabinetMedicineRepository;
import com.medicare.backend.features.cabinet.repository.CabinetMedicineIdempotencyRecordRepository;
import com.medicare.backend.features.cabinet.repository.MedicineCabinetRepository;
import com.medicare.backend.features.cabinet.service.MedicineCabinetService;
import com.medicare.backend.features.family.entity.Family;
import com.medicare.backend.features.family.repository.FamilyRepository;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.auth.entity.User;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Transactional;

import com.medicare.backend.features.medication.enums.MedicineUnit;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class MedicineCabinetServiceImpl implements MedicineCabinetService {

    private static final java.time.ZoneId BUSINESS_ZONE = java.time.ZoneId.of("Asia/Ho_Chi_Minh");
    private static final BigDecimal MAX_QUANTITY = new BigDecimal("999999999.999");
    private static final int MAX_CABINET_NAME_LENGTH = 100;
    private static final int MAX_MEDICINE_NAME_LENGTH = 200;
    private static final int MAX_UNIT_LENGTH = 50;
    private static final int MAX_MEDICINE_NOTES_LENGTH = 2000;
    private static final String DEFAULT_CABINET_NAME = "Tủ thuốc gia đình";
    private static final String IDEMPOTENCY_NAMESPACE = "cabinet-medicine:";
    private static final Duration IDEMPOTENCY_RETENTION = Duration.ofHours(24);

    private final MedicineCabinetRepository cabinetRepository;
    private final CabinetMedicineRepository medicineRepository;
    private final FamilyRepository familyRepository;
    private final CabinetMapper cabinetMapper;
    private final FamilySecurityUtil familySecurityUtil;
    private final CabinetMedicineIdempotencyRecordRepository idempotencyRecordRepository;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional
    public MedicineCabinetResponse createCabinet(CabinetCreateRequest request) {
        if (request == null) {
            throw new BadRequestException("Cabinet request is required");
        }
        requirePositiveId(request.getFamilyId(), "Mã gia đình không hợp lệ");
        String cabinetName = normalizeCabinetName(request.getName());
        familySecurityUtil.checkUserBelongsToFamily(request.getFamilyId());

        Family family = familyRepository.findByIdForUpdate(request.getFamilyId())
                .orElseThrow(() -> new ResourceNotFoundException("Family", "id", request.getFamilyId().toString()));

        Optional<MedicineCabinet> existing = cabinetRepository.findByFamilyId(request.getFamilyId());
        if (existing.isPresent()) {
            throw new IllegalArgumentException("Gia đình này đã có tủ thuốc");
        }

        MedicineCabinet cabinet = MedicineCabinet.builder()
                .family(family)
                .name(cabinetName)
                .build();

        MedicineCabinet saved = cabinetRepository.save(cabinet);
        return cabinetMapper.toCabinetResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public MedicineCabinetResponse getFamilyCabinet(Long familyId) {
        requirePositiveId(familyId, "Mã gia đình không hợp lệ");
        familySecurityUtil.checkUserBelongsToFamily(familyId);

        if (!familyRepository.existsById(familyId)) {
            throw new ResourceNotFoundException("Family", "id", familyId.toString());
        }

        MedicineCabinet cabinet = cabinetRepository.findByFamilyId(familyId)
                .orElseThrow(() -> new ResourceNotFoundException("MedicineCabinet", "familyId", familyId.toString()));

        MedicineCabinetResponse response = cabinetMapper.toCabinetResponse(cabinet);

        List<CabinetMedicine> medicines = medicineRepository.findByCabinetId(cabinet.getId());
        response.setMedicines(medicines.stream().map(cabinetMapper::toMedicineResponse).collect(Collectors.toList()));

        return response;
    }

    @Override
    @Transactional
    public CabinetMedicineResponse addMedicine(Long cabinetId, CabinetMedicineRequest request) {
        return addMedicine(cabinetId, request, null);
    }

    @Override
    @Transactional
    public CabinetMedicineResponse addMedicine(
            Long cabinetId,
            CabinetMedicineRequest request,
            String idempotencyKey
    ) {
        requirePositiveId(cabinetId, "Mã tủ thuốc không hợp lệ");
        validateAddRequest(request);
        MedicineCabinet cabinet = cabinetRepository.findByIdForUpdate(cabinetId)
                .orElseThrow(() -> new ResourceNotFoundException("MedicineCabinet", "id", cabinetId.toString()));
        assertCabinetAccess(cabinet);

        if (idempotencyKey == null || idempotencyRecordRepository == null) {
            return addMedicineInternal(cabinetId, cabinet, request);
        }

        User currentUser = familySecurityUtil.getCurrentUser();
        String trimmedKey = idempotencyKey.trim();
        if (trimmedKey.isEmpty() || trimmedKey.length() > 128) {
            throw BadRequestException.internal("X-Idempotency-Key must be non-blank and at most 128 characters");
        }

        String keyHash = sha256Hex(IDEMPOTENCY_NAMESPACE + trimmedKey);
        String requestHash = hashAddRequest(cabinetId, request);
        Optional<CabinetMedicineIdempotencyRecord> existing =
                idempotencyRecordRepository.findByUserIdAndKeyHash(currentUser.getId(), keyHash);
        if (existing.isPresent()) {
            Optional<CabinetMedicineResponse> cached = evaluateIdempotencyRecord(
                    existing.get(), cabinetId, requestHash);
            if (cached.isPresent()) {
                return cached.get();
            }
        }

        Instant expiresAt = Instant.now().plus(IDEMPOTENCY_RETENTION);
        int claimed = idempotencyRecordRepository.tryClaim(
                currentUser.getId(), cabinetId, keyHash, requestHash, expiresAt);
        if (claimed == 0) {
            Optional<CabinetMedicineIdempotencyRecord> raced =
                    idempotencyRecordRepository.findByUserIdAndKeyHash(currentUser.getId(), keyHash);
            if (raced.isPresent()) {
                Optional<CabinetMedicineResponse> cached = evaluateIdempotencyRecord(
                        raced.get(), cabinetId, requestHash);
                if (cached.isPresent()) {
                    return cached.get();
                }
            }
            throw new DuplicateResourceException("Yêu cầu thêm thuốc đang được xử lý, vui lòng thử lại sau.");
        }

        CabinetMedicineIdempotencyRecord claim = idempotencyRecordRepository
                .findByUserIdAndKeyHash(currentUser.getId(), keyHash)
                .orElseThrow(() -> new IllegalStateException("Idempotency claim was not persisted"));

        try {
            CabinetMedicineResponse response = addMedicineInternal(cabinetId, cabinet, request);
            try {
                claim.setResponseJson(jsonMapper().writeValueAsString(response));
            } catch (com.fasterxml.jackson.core.JsonProcessingException serializationException) {
                throw new UpstreamServiceException("Không thể lưu kết quả thêm thuốc.", serializationException);
            }
            claim.setStatus("COMPLETED");
            idempotencyRecordRepository.save(claim);
            return response;
        } catch (Exception ex) {
            try {
                idempotencyRecordRepository.delete(claim);
            } catch (Exception ignored) {
                // The outer transaction will roll back the claim when the operation fails.
            }
            throw ex;
        }
    }

    private CabinetMedicineResponse addMedicineInternal(
            Long cabinetId,
            MedicineCabinet cabinet,
            CabinetMedicineRequest request
    ) {
        String normalizedName = normalizeMedicineName(request.getMedicineName());
        String normalizedUnit = normalizeOptionalText(request.getUnit(), MAX_UNIT_LENGTH,
                "Đơn vị không được vượt quá " + MAX_UNIT_LENGTH + " ký tự");
        String normalizedNotes = normalizeOptionalText(request.getNotes(), MAX_MEDICINE_NOTES_LENGTH,
                "Ghi chú không được vượt quá " + MAX_MEDICINE_NOTES_LENGTH + " ký tự");

        Optional<CabinetMedicine> existing = medicineRepository
                .findByCabinetIdAndMedicineNameIgnoreCase(cabinetId, normalizedName);

        CabinetMedicine medicine;
        if (existing.isPresent()) {
            medicine = existing.get();

            MedicineUnit existingUnit = medicine.getInventoryUnit();
            MedicineUnit requestUnit = request.getInventoryUnit();
            if (existingUnit != null && requestUnit != null && !existingUnit.equals(requestUnit)) {
                throw new BadRequestException("Không thể gộp thuốc có đơn vị chuẩn hóa khác nhau ("
                        + existingUnit + " vs " + requestUnit + ")");
            }
            if (existingUnit == null && requestUnit != null) {
                medicine.setInventoryUnit(requestUnit);
            }

            BigDecimal currentQty = medicine.getQuantity() != null ? medicine.getQuantity() : BigDecimal.ZERO;
            medicine.setQuantity(currentQty.add(request.getQuantity()));
            if (normalizedUnit != null) medicine.setUnit(normalizedUnit);
            if (request.getExpiryDate() != null) medicine.setExpiryDate(request.getExpiryDate());
            if (normalizedNotes != null) medicine.setNotes(normalizedNotes);
        } else {
            medicine = CabinetMedicine.builder()
                    .cabinet(cabinet)
                    .medicineName(normalizedName)
                    .quantity(request.getQuantity())
                    .unit(normalizedUnit)
                    .inventoryUnit(request.getInventoryUnit())
                    .expiryDate(request.getExpiryDate())
                    .notes(normalizedNotes)
                    .build();
        }

        CabinetMedicine saved = medicineRepository.save(medicine);
        return cabinetMapper.toMedicineResponse(saved);
    }

    private void validateAddRequest(CabinetMedicineRequest request) {
        if (request == null) {
            throw new BadRequestException("Dữ liệu thuốc không được để trống");
        }
        validateExpiryDate(request.getExpiryDate());
        normalizeMedicineName(request.getMedicineName());
        normalizeOptionalText(request.getUnit(), MAX_UNIT_LENGTH,
                "Đơn vị không được vượt quá " + MAX_UNIT_LENGTH + " ký tự");
        normalizeOptionalText(request.getNotes(), MAX_MEDICINE_NOTES_LENGTH,
                "Ghi chú không được vượt quá " + MAX_MEDICINE_NOTES_LENGTH + " ký tự");
        if (request.getQuantity() == null || request.getQuantity().compareTo(new BigDecimal("0.001")) < 0) {
            throw new BadRequestException("Số lượng phải lớn hơn hoặc bằng 0.001");
        }
        if (request.getQuantity().stripTrailingZeros().scale() > 3) {
            throw new BadRequestException("Số lượng không được vượt quá 3 chữ số thập phân");
        }
        if (request.getQuantity().compareTo(MAX_QUANTITY) > 0) {
            throw new BadRequestException("Số lượng không được vượt quá 999999999.999");
        }
    }

    private Optional<CabinetMedicineResponse> evaluateIdempotencyRecord(
            CabinetMedicineIdempotencyRecord record,
            Long cabinetId,
            String requestHash
    ) {
        if (record.getExpiresAt() != null && !record.getExpiresAt().isAfter(Instant.now())) {
            idempotencyRecordRepository.delete(record);
            idempotencyRecordRepository.flush();
            return Optional.empty();
        }
        if ("COMPLETED".equals(record.getStatus())) {
            if (!cabinetId.equals(record.getCabinetId()) || !requestHash.equals(record.getRequestHash())) {
                throw BadRequestException.internal("Payload hash mismatch for idempotency key");
            }
            try {
                return Optional.of(jsonMapper().readValue(
                        record.getResponseJson(), CabinetMedicineResponse.class));
            } catch (Exception ex) {
                throw new UpstreamServiceException("Dữ liệu thêm thuốc đã lưu không hợp lệ.", ex);
            }
        }
        if ("IN_PROGRESS".equals(record.getStatus())) {
            throw new DuplicateResourceException("Yêu cầu thêm thuốc đang được xử lý, vui lòng thử lại sau.");
        }
        return Optional.empty();
    }

    private String hashAddRequest(Long cabinetId, CabinetMedicineRequest request) {
        StringBuilder payload = new StringBuilder();
        appendCanonical(payload, cabinetId);
        appendCanonical(payload, request.getMedicineName() == null ? null : request.getMedicineName().trim());
        appendCanonical(payload, request.getQuantity().stripTrailingZeros().toPlainString());
        appendCanonical(payload, request.getUnit());
        appendCanonical(payload, request.getInventoryUnit() == null ? null : request.getInventoryUnit().name());
        appendCanonical(payload, request.getExpiryDate());
        appendCanonical(payload, request.getNotes());
        return sha256Hex(payload.toString());
    }

    private void appendCanonical(StringBuilder payload, Object value) {
        String normalized = value == null ? "<null>" : value.toString();
        payload.append(normalized.length()).append(':').append(normalized).append('|');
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

    private ObjectMapper jsonMapper() {
        return objectMapper != null ? objectMapper : new ObjectMapper();
    }
    @Override
    @Transactional
    public CabinetMedicineResponse updateMedicine(Long cabinetId, Long medicineId, CabinetMedicineUpdateRequest request) {
        if (request == null) {
            throw new BadRequestException("Cabinet medicine update request is required");
        }
        requirePositiveId(cabinetId, "Mã tủ thuốc không hợp lệ");
        requirePositiveId(medicineId, "Mã thuốc không hợp lệ");
        validateUpdateRequest(request);
        MedicineCabinet cabinet = cabinetRepository.findByIdForUpdate(cabinetId)
                .orElseThrow(() -> new ResourceNotFoundException("MedicineCabinet", "id", cabinetId.toString()));
        assertCabinetAccess(cabinet);
        CabinetMedicine medicine = medicineRepository.findByIdForUpdate(medicineId)
                .orElseThrow(() -> new ResourceNotFoundException("CabinetMedicine", "id", medicineId.toString()));

        if (!medicine.getCabinet().getId().equals(cabinetId)) {
            throw new BadRequestException("Thuốc không thuộc tủ thuốc đã chọn");
        }

        if (request.getMedicineName() != null) {
            String normalizedName = normalizeMedicineName(request.getMedicineName());
            if (!normalizedName.equalsIgnoreCase(medicine.getMedicineName())) {
                Optional<CabinetMedicine> existing = medicineRepository
                        .findByCabinetIdAndMedicineNameIgnoreCase(cabinetId, normalizedName);
                if (existing.isPresent()) {
                    throw new BadRequestException("Thuốc này đã tồn tại trong tủ thuốc");
                }
            }
            medicine.setMedicineName(normalizedName);
        }

        if (request.getQuantity() != null) {
            if (request.getQuantity().compareTo(BigDecimal.ZERO) < 0) {
                throw new BadRequestException("Số lượng không được âm");
            }
            if (request.getQuantity().stripTrailingZeros().scale() > 3) {
                throw new BadRequestException("Số lượng không được vượt quá 3 chữ số thập phân");
            }
            if (request.getQuantity().compareTo(MAX_QUANTITY) > 0) {
                throw new BadRequestException("Số lượng không được vượt quá 999999999.999");
            }
            medicine.setQuantity(request.getQuantity());
        }

        if (request.getInventoryUnit() != null) {
            MedicineUnit currentUnit = medicine.getInventoryUnit();
            MedicineUnit newUnit = request.getInventoryUnit();
            if (currentUnit != null && !currentUnit.equals(newUnit)) {
                BigDecimal currentQty = medicine.getQuantity() != null ? medicine.getQuantity() : BigDecimal.ZERO;
                if (currentQty.compareTo(BigDecimal.ZERO) > 0) {
                    throw new BadRequestException("Không thể đổi đơn vị chuẩn hóa khi số lượng thuốc trong kho lớn hơn 0");
                }
            }
            medicine.setInventoryUnit(newUnit);
        }

        if (request.getUnit() != null) {
            medicine.setUnit(normalizeOptionalText(request.getUnit(), MAX_UNIT_LENGTH,
                    "Đơn vị không được vượt quá " + MAX_UNIT_LENGTH + " ký tự"));
        }
        if (request.getExpiryDate() != null) medicine.setExpiryDate(request.getExpiryDate());
        if (request.getNotes() != null) {
            medicine.setNotes(normalizeOptionalText(request.getNotes(), MAX_MEDICINE_NOTES_LENGTH,
                    "Ghi chú không được vượt quá " + MAX_MEDICINE_NOTES_LENGTH + " ký tự"));
        }

        CabinetMedicine updated = medicineRepository.save(medicine);
        return cabinetMapper.toMedicineResponse(updated);
    }

    @Override
    @Transactional
    public void removeMedicine(Long cabinetId, Long medicineId) {
        requirePositiveId(cabinetId, "Mã tủ thuốc không hợp lệ");
        requirePositiveId(medicineId, "Mã thuốc không hợp lệ");
        CabinetMedicine medicine = medicineRepository.findByIdForUpdate(medicineId)
                .orElseThrow(() -> new ResourceNotFoundException("CabinetMedicine", "id", medicineId.toString()));
        assertCabinetAccess(medicine.getCabinet());

        if (!medicine.getCabinet().getId().equals(cabinetId)) {
            throw new IllegalArgumentException("Thuốc không thuộc tủ thuốc đã chọn");
        }

        medicineRepository.delete(medicine);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CabinetMedicineResponse> getMedicines(Long cabinetId, String status) {
        requirePositiveId(cabinetId, "Mã tủ thuốc không hợp lệ");
        MedicineCabinet cabinet = cabinetRepository.findById(cabinetId)
                .orElseThrow(() -> new ResourceNotFoundException("MedicineCabinet", "id", cabinetId.toString()));
        assertCabinetAccess(cabinet);

        List<CabinetMedicine> medicines;
        if ("expired".equalsIgnoreCase(status)) {
            medicines = medicineRepository.findByCabinetIdAndExpiryDateBefore(cabinetId, LocalDate.now(BUSINESS_ZONE));
        } else if ("low-stock".equalsIgnoreCase(status)) {
            medicines = medicineRepository.findByCabinetIdAndQuantityLessThanEqual(cabinetId, new BigDecimal("5"));
        } else {
            medicines = medicineRepository.findByCabinetId(cabinetId);
        }

        return medicines.stream()
                .map(cabinetMapper::toMedicineResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<CabinetMedicineResponse> getMedicinesPage(Long cabinetId, String status, Pageable pageable) {
        requirePositiveId(cabinetId, "Mã tủ thuốc không hợp lệ");
        MedicineCabinet cabinet = cabinetRepository.findById(cabinetId)
                .orElseThrow(() -> new ResourceNotFoundException("MedicineCabinet", "id", cabinetId.toString()));
        assertCabinetAccess(cabinet);

        org.springframework.data.domain.Page<CabinetMedicine> medicines;
        if ("expired".equalsIgnoreCase(status)) {
            medicines = medicineRepository.findExpiredPageByCabinetId(
                    cabinetId, LocalDate.now(BUSINESS_ZONE), pageable);
        } else if ("low-stock".equalsIgnoreCase(status)) {
            medicines = medicineRepository.findLowStockPageByCabinetId(
                    cabinetId, new BigDecimal("5"), pageable);
        } else {
            medicines = medicineRepository.findPageByCabinetId(cabinetId, pageable);
        }

        return PageResponse.of(medicines.map(cabinetMapper::toMedicineResponse));
    }

    private void assertCabinetAccess(MedicineCabinet cabinet) {
        familySecurityUtil.checkUserBelongsToFamily(cabinet.getFamily().getId());
    }

    private void validateExpiryDate(LocalDate expiryDate) {
        if (expiryDate != null && expiryDate.isBefore(LocalDate.now(BUSINESS_ZONE))) {
            throw new BadRequestException("Ngày hết hạn không được nằm trong quá khứ");
        }
    }

    private void validateUpdateRequest(CabinetMedicineUpdateRequest request) {
        validateExpiryDate(request.getExpiryDate());
        if (request.getMedicineName() != null) {
            normalizeMedicineName(request.getMedicineName());
        }
        normalizeOptionalText(request.getUnit(), MAX_UNIT_LENGTH,
                "Đơn vị không được vượt quá " + MAX_UNIT_LENGTH + " ký tự");
        normalizeOptionalText(request.getNotes(), MAX_MEDICINE_NOTES_LENGTH,
                "Ghi chú không được vượt quá " + MAX_MEDICINE_NOTES_LENGTH + " ký tự");
    }

    private String normalizeCabinetName(String name) {
        if (name == null || name.isBlank()) {
            return DEFAULT_CABINET_NAME;
        }
        String normalized = name.trim();
        if (normalized.length() > MAX_CABINET_NAME_LENGTH) {
            throw new BadRequestException("Tên tủ thuốc không được vượt quá " + MAX_CABINET_NAME_LENGTH + " ký tự");
        }
        return normalized;
    }

    private String normalizeMedicineName(String name) {
        if (name == null || name.isBlank()) {
            throw new BadRequestException("Tên thuốc không được để trống");
        }
        String normalized = name.trim();
        if (normalized.length() > MAX_MEDICINE_NAME_LENGTH) {
            throw new BadRequestException("Tên thuốc không được vượt quá " + MAX_MEDICINE_NAME_LENGTH + " ký tự");
        }
        return normalized;
    }

    private String normalizeOptionalText(String value, int maxLength, String message) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim();
        if (normalized.length() > maxLength) {
            throw new BadRequestException(message);
        }
        return normalized;
    }

    private void requirePositiveId(Long id, String message) {
        if (id == null || id <= 0) {
            throw new BadRequestException(message);
        }
    }
}

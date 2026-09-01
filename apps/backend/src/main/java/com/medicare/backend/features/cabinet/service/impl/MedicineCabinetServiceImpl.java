package com.medicare.backend.features.cabinet.service.impl;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.cabinet.dto.request.CabinetCreateRequest;
import com.medicare.backend.features.cabinet.dto.request.CabinetMedicineRequest;
import com.medicare.backend.features.cabinet.dto.request.CabinetMedicineUpdateRequest;
import com.medicare.backend.features.cabinet.dto.response.CabinetMedicineResponse;
import com.medicare.backend.features.cabinet.dto.response.MedicineCabinetResponse;
import com.medicare.backend.features.cabinet.entity.CabinetMedicine;
import com.medicare.backend.features.cabinet.entity.MedicineCabinet;
import com.medicare.backend.features.cabinet.mapper.CabinetMapper;
import com.medicare.backend.features.cabinet.repository.CabinetMedicineRepository;
import com.medicare.backend.features.cabinet.repository.MedicineCabinetRepository;
import com.medicare.backend.features.cabinet.service.MedicineCabinetService;
import com.medicare.backend.features.family.entity.Family;
import com.medicare.backend.features.family.repository.FamilyRepository;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.medicare.backend.features.medication.enums.MedicineUnit;

import java.math.BigDecimal;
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

    private final MedicineCabinetRepository cabinetRepository;
    private final CabinetMedicineRepository medicineRepository;
    private final FamilyRepository familyRepository;
    private final CabinetMapper cabinetMapper;
    private final FamilySecurityUtil familySecurityUtil;

    @Override
    @Transactional
    public MedicineCabinetResponse createCabinet(CabinetCreateRequest request) {
        familySecurityUtil.checkUserBelongsToFamily(request.getFamilyId());

        Family family = familyRepository.findByIdForUpdate(request.getFamilyId())
                .orElseThrow(() -> new ResourceNotFoundException("Family", "id", request.getFamilyId().toString()));

        Optional<MedicineCabinet> existing = cabinetRepository.findByFamilyId(request.getFamilyId());
        if (existing.isPresent()) {
            throw new IllegalArgumentException("Gia đình này đã có tủ thuốc");
        }

        MedicineCabinet cabinet = MedicineCabinet.builder()
                .family(family)
                .name(request.getName() != null ? request.getName() : "Tủ thuốc gia đình")
                .build();

        MedicineCabinet saved = cabinetRepository.save(cabinet);
        return cabinetMapper.toCabinetResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public MedicineCabinetResponse getFamilyCabinet(Long familyId) {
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
        MedicineCabinet cabinet = cabinetRepository.findByIdForUpdate(cabinetId)
                .orElseThrow(() -> new ResourceNotFoundException("MedicineCabinet", "id", cabinetId.toString()));
        assertCabinetAccess(cabinet);
        validateExpiryDate(request.getExpiryDate());

        if (request.getMedicineName() == null || request.getMedicineName().trim().isEmpty()) {
            throw new BadRequestException("Tên thuốc không được để trống");
        }
        if (request.getQuantity() == null || request.getQuantity().compareTo(new BigDecimal("0.001")) < 0) {
            throw new BadRequestException("Số lượng phải lớn hơn hoặc bằng 0.001");
        }
        if (request.getQuantity().stripTrailingZeros().scale() > 3) {
            throw new BadRequestException("Số lượng không được vượt quá 3 chữ số thập phân");
        }
        if (request.getQuantity().compareTo(MAX_QUANTITY) > 0) {
            throw new BadRequestException("Số lượng không được vượt quá 999999999.999");
        }

        String normalizedName = request.getMedicineName().trim();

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
            if (request.getUnit() != null) medicine.setUnit(request.getUnit());
            if (request.getExpiryDate() != null) medicine.setExpiryDate(request.getExpiryDate());
            if (request.getNotes() != null) medicine.setNotes(request.getNotes());
        } else {
            medicine = CabinetMedicine.builder()
                    .cabinet(cabinet)
                    .medicineName(normalizedName)
                    .quantity(request.getQuantity())
                    .unit(request.getUnit())
                    .inventoryUnit(request.getInventoryUnit())
                    .expiryDate(request.getExpiryDate())
                    .notes(request.getNotes())
                    .build();
        }

        CabinetMedicine saved = medicineRepository.save(medicine);
        return cabinetMapper.toMedicineResponse(saved);
    }

    @Override
    @Transactional
    public CabinetMedicineResponse updateMedicine(Long cabinetId, Long medicineId, CabinetMedicineUpdateRequest request) {
        MedicineCabinet cabinet = cabinetRepository.findByIdForUpdate(cabinetId)
                .orElseThrow(() -> new ResourceNotFoundException("MedicineCabinet", "id", cabinetId.toString()));
        assertCabinetAccess(cabinet);
        validateExpiryDate(request.getExpiryDate());

        CabinetMedicine medicine = medicineRepository.findByIdForUpdate(medicineId)
                .orElseThrow(() -> new ResourceNotFoundException("CabinetMedicine", "id", medicineId.toString()));

        if (!medicine.getCabinet().getId().equals(cabinetId)) {
            throw new BadRequestException("Thuốc không thuộc tủ thuốc đã chọn");
        }

        if (request.getMedicineName() != null) {
            String normalizedName = request.getMedicineName().trim();
            if (normalizedName.isEmpty()) {
                throw new BadRequestException("Tên thuốc không được để trống");
            }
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

        if (request.getUnit() != null) medicine.setUnit(request.getUnit());
        if (request.getExpiryDate() != null) medicine.setExpiryDate(request.getExpiryDate());
        if (request.getNotes() != null) medicine.setNotes(request.getNotes());

        CabinetMedicine updated = medicineRepository.save(medicine);
        return cabinetMapper.toMedicineResponse(updated);
    }

    @Override
    @Transactional
    public void removeMedicine(Long cabinetId, Long medicineId) {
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

    private void assertCabinetAccess(MedicineCabinet cabinet) {
        familySecurityUtil.checkUserBelongsToFamily(cabinet.getFamily().getId());
    }

    private void validateExpiryDate(LocalDate expiryDate) {
        if (expiryDate != null && expiryDate.isBefore(LocalDate.now(BUSINESS_ZONE))) {
            throw new BadRequestException("Ngày hết hạn không được nằm trong quá khứ");
        }
    }
}

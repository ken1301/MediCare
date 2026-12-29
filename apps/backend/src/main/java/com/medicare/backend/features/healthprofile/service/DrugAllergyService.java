package com.medicare.backend.features.healthprofile.service;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.careagent.catalog.MedicineCatalog;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.healthprofile.dto.DeclaredAllergy;
import com.medicare.backend.features.healthprofile.dto.request.UpdateDrugAllergiesRequest;
import com.medicare.backend.features.healthprofile.dto.response.DrugAllergiesResponse;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.entity.HealthProfileDrugAllergy;
import com.medicare.backend.features.healthprofile.enums.DrugAllergyKind;
import com.medicare.backend.features.healthprofile.enums.DrugAllergyStatus;
import com.medicare.backend.features.healthprofile.repository.HealthProfileDrugAllergyRepository;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Drug allergies picked from the shared catalog, next to the free-text allergy note. */
@Service
@RequiredArgsConstructor
public class DrugAllergyService {

    private static final int MAX_ITEMS = 50;

    private final HealthProfileRepository profiles;
    private final HealthProfileDrugAllergyRepository allergies;
    private final FamilySecurityUtil familySecurityUtil;
    private final MedicineCatalog catalog;

    @Transactional(readOnly = true)
    public DrugAllergiesResponse get(Long profileId) {
        HealthProfile profile = familySecurityUtil.checkCanReadHealthProfile(profileId);
        return toResponse(profile.getDrugAllergyStatus(), declared(profileId));
    }

    @Transactional
    public DrugAllergiesResponse update(Long profileId, UpdateDrugAllergiesRequest request) {
        familySecurityUtil.checkCanWriteHealthProfile(profileId);
        List<DeclaredAllergy> items = validItems(request);
        HealthProfile profile = profiles.findByIdForUpdateAndDeletedAtIsNull(profileId)
                .orElseThrow(() -> new ResourceNotFoundException("HealthProfile", "id", String.valueOf(profileId)));
        profile.setDrugAllergyStatus(request.status());
        profiles.save(profile);
        allergies.deleteAllForProfile(profileId);
        allergies.saveAll(items.stream()
                .map(item -> HealthProfileDrugAllergy.builder()
                        .healthProfile(profile)
                        .kind(item.kind())
                        .catalogKey(item.key())
                        .build())
                .toList());
        return toResponse(request.status(), items);
    }

    /** For callers that have already checked access to the profile. */
    @Transactional(readOnly = true)
    public List<DeclaredAllergy> declared(Long profileId) {
        return allergies.findAllByHealthProfileIdOrderByKindAscCatalogKeyAsc(profileId).stream()
                .map(allergy -> new DeclaredAllergy(allergy.getKind(), allergy.getCatalogKey()))
                .toList();
    }

    private List<DeclaredAllergy> validItems(UpdateDrugAllergiesRequest request) {
        if (request == null || request.status() == null) {
            throw new BadRequestException("Vui lòng chọn tình trạng dị ứng thuốc.");
        }
        List<DeclaredAllergy> items = request.items() == null ? List.of() : request.items();
        if (request.status() != DrugAllergyStatus.DECLARED) {
            if (!items.isEmpty()) {
                throw new BadRequestException("Chỉ chọn thuốc khi hồ sơ có dị ứng thuốc.");
            }
            return List.of();
        }
        if (items.isEmpty()) {
            throw new BadRequestException("Vui lòng chọn ít nhất một thuốc hoặc nhóm thuốc.");
        }
        if (items.size() > MAX_ITEMS || !items.stream().allMatch(this::isListed)) {
            throw new BadRequestException("Danh sách dị ứng thuốc không hợp lệ.");
        }
        return items.stream().distinct().toList();
    }

    private boolean isListed(DeclaredAllergy item) {
        if (item == null || item.kind() == null || item.key() == null) {
            return false;
        }
        return item.kind() == DrugAllergyKind.GROUP
                ? catalog.hasGroup(item.key())
                : catalog.hasIngredient(item.key());
    }

    private DrugAllergiesResponse toResponse(DrugAllergyStatus status, List<DeclaredAllergy> items) {
        return new DrugAllergiesResponse(status, items.stream()
                .map(item -> new DrugAllergiesResponse.Item(
                        item.kind(), item.key(), catalog.label(item.kind(), item.key())))
                .toList());
    }
}

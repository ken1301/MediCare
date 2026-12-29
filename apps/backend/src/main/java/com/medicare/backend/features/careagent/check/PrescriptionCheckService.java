package com.medicare.backend.features.careagent.check;

import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import com.medicare.backend.features.healthprofile.service.DrugAllergyService;
import com.medicare.backend.features.medication.entity.Medication;
import com.medicare.backend.features.medication.repository.MedicationRepository;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Loads what the profile already has and runs {@link PrescriptionChecker}. Saves nothing. */
@Service
@RequiredArgsConstructor
public class PrescriptionCheckService {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final FamilySecurityUtil familySecurityUtil;
    private final HealthProfileRepository profiles;
    private final DrugAllergyService drugAllergies;
    private final MedicationRepository medications;
    private final PrescriptionChecker checker;

    /** Needs write access: the check is the step before saving. */
    @Transactional(readOnly = true)
    public PrescriptionCheckResult check(Long profileId, List<String> medicineNames) {
        familySecurityUtil.checkCanWriteHealthProfile(profileId);
        HealthProfile profile = profiles.findByIdAndDeletedAtIsNull(profileId)
                .orElseThrow(() -> new ResourceNotFoundException("HealthProfile", "id", String.valueOf(profileId)));
        List<String> current = medications
                .findCurrentByHealthProfileId(profileId, LocalDate.now(BUSINESS_ZONE)).stream()
                .map(Medication::getMedicineName)
                .toList();
        String note = profile.getAllergies();
        return checker.check(medicineNames, current, profile.getDrugAllergyStatus(),
                drugAllergies.declared(profileId), note == null || note.isBlank() ? null : note);
    }
}

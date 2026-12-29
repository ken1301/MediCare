package com.medicare.backend.features.careagent.check;

import com.medicare.backend.features.healthprofile.enums.DrugAllergyStatus;
import java.util.List;

/** {@code checkHash} covers everything else here, so a changed hash means the user must look again. */
public record PrescriptionCheckResult(
        List<CheckItem> items,
        DrugAllergyStatus allergyStatus,
        String allergyNote,
        List<String> uncheckedActiveMedicines,
        String checkHash) {}

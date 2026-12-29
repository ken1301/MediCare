package com.medicare.backend.features.healthprofile.dto.request;

import com.medicare.backend.features.healthprofile.dto.DeclaredAllergy;
import com.medicare.backend.features.healthprofile.enums.DrugAllergyStatus;
import java.util.List;

public record UpdateDrugAllergiesRequest(DrugAllergyStatus status, List<DeclaredAllergy> items) {}

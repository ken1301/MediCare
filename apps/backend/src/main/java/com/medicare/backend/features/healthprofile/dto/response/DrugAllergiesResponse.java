package com.medicare.backend.features.healthprofile.dto.response;

import com.medicare.backend.features.healthprofile.enums.DrugAllergyKind;
import com.medicare.backend.features.healthprofile.enums.DrugAllergyStatus;
import java.util.List;

public record DrugAllergiesResponse(DrugAllergyStatus status, List<Item> items) {

    public record Item(DrugAllergyKind kind, String key, String label) {}
}

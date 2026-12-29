package com.medicare.backend.features.healthprofile.dto;

import com.medicare.backend.features.healthprofile.enums.DrugAllergyKind;

/** A drug allergy as a key of the shared medicine catalog. */
public record DeclaredAllergy(DrugAllergyKind kind, String key) {}

package com.medicare.backend.features.careagent.check;

import java.util.List;

public record CheckFinding(
        CheckFindingCode code, String ingredient, String allergyLabel, List<String> otherMedicines) {}

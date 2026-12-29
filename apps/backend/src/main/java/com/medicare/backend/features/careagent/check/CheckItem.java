package com.medicare.backend.features.careagent.check;

import java.util.List;

/** One reviewed medicine; an empty list of findings means nothing was found, not that it is safe. */
public record CheckItem(int index, String medicineName, List<CheckFinding> findings) {}

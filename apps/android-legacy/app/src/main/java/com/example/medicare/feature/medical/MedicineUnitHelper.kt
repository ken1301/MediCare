package com.example.medicare.feature.medical

import com.example.medicare.feature.medical.data.remote.MedicineUnit
import java.math.BigDecimal
import java.math.RoundingMode

data class MedicineUnitOption(
    val unit: MedicineUnit,
    val label: String
)

val PRACTICAL_MEDICINE_UNITS: List<MedicineUnitOption> = listOf(
    MedicineUnitOption(MedicineUnit.TABLET, "viên"),
    MedicineUnitOption(MedicineUnit.CAPSULE, "viên nang"),
    MedicineUnitOption(MedicineUnit.ML, "ml"),
    MedicineUnitOption(MedicineUnit.DROP, "giọt"),
    MedicineUnitOption(MedicineUnit.PUFF, "nhát xịt"),
    MedicineUnitOption(MedicineUnit.SACHET, "gói"),
    MedicineUnitOption(MedicineUnit.AMPOULE, "ống"),
    MedicineUnitOption(MedicineUnit.VIAL, "lọ"),
    MedicineUnitOption(MedicineUnit.TUBE, "tuýp"),
    MedicineUnitOption(MedicineUnit.BOTTLE, "chai"),
    MedicineUnitOption(MedicineUnit.PATCH, "miếng dán"),
    MedicineUnitOption(MedicineUnit.DOSE, "liều"),
)

fun MedicineUnit.getDisplayName(): String = when (this) {
    MedicineUnit.TABLET -> "viên"
    MedicineUnit.CAPSULE -> "viên nang"
    MedicineUnit.ML -> "ml"
    MedicineUnit.MG -> "mg"
    MedicineUnit.G -> "g"
    MedicineUnit.DROP -> "giọt"
    MedicineUnit.PUFF -> "nhát xịt"
    MedicineUnit.SACHET -> "gói"
    MedicineUnit.PIECE -> "miếng"
    MedicineUnit.VIAL -> "lọ"
    MedicineUnit.AMPOULE -> "ống"
    MedicineUnit.TUBE -> "tuýp"
    MedicineUnit.SPRAY -> "lần xịt"
    MedicineUnit.PATCH -> "miếng dán"
    MedicineUnit.BOTTLE -> "chai"
    MedicineUnit.DOSE -> "liều"
    MedicineUnit.OTHER -> "khác"
}

fun parseMedicineUnit(text: String?): MedicineUnit? {
    if (text.isNullOrBlank()) return null
    val raw = text.trim().lowercase()
    return when (raw) {
        "viên", "vien", "tablet", "tablets" -> MedicineUnit.TABLET
        "viên nang", "vien nang", "capsule", "capsules" -> MedicineUnit.CAPSULE
        "ml", "milliliter" -> MedicineUnit.ML
        "mg", "milligram" -> MedicineUnit.MG
        "g", "gram" -> MedicineUnit.G
        "giọt", "giot", "drop", "drops" -> MedicineUnit.DROP
        "nhát xịt", "nhat xit", "puff", "puffs" -> MedicineUnit.PUFF
        "gói", "goi", "sachet", "sachets" -> MedicineUnit.SACHET
        "miếng", "mieng", "piece", "pieces" -> MedicineUnit.PIECE
        "lọ", "lo", "vial", "vials" -> MedicineUnit.VIAL
        "ống", "ong", "ampoule", "ampoules", "amp" -> MedicineUnit.AMPOULE
        "tuýp", "tuyp", "tube", "tubes" -> MedicineUnit.TUBE
        "lần xịt", "lan xit", "spray", "sprays" -> MedicineUnit.SPRAY
        "miếng dán", "mieng dan", "patch", "patches" -> MedicineUnit.PATCH
        "chai", "bottle", "bottles" -> MedicineUnit.BOTTLE
        "liều", "lieu", "dose", "doses" -> MedicineUnit.DOSE
        "khác", "khac", "other" -> MedicineUnit.OTHER
        else -> MedicineUnit.entries.find { it.name.equals(raw, ignoreCase = true) }
    }
}

fun formatQuantity(quantity: Double): String {
    if (!quantity.isFinite() || quantity == 0.0 || quantity == -0.0) return "0"
    val bd = BigDecimal.valueOf(quantity)
        .setScale(3, RoundingMode.HALF_UP)
        .stripTrailingZeros()
    return bd.toPlainString()
}

fun sanitizeDecimalInput(input: String): String {
    val normalized = input.replace(',', '.')
    val dotCount = normalized.count { it == '.' }
    if (dotCount == 0) {
        return normalized.filter { it.isDigit() }
    }
    val parts = normalized.split('.')
    val integerPart = parts[0].filter { it.isDigit() }
    val decimalPart = parts.drop(1).joinToString("").filter { it.isDigit() }
    return "$integerPart.$decimalPart"
}

fun hasValidDecimalScale(value: Double, maxDecimals: Int = 3): Boolean {
    if (!value.isFinite()) return false
    val bd = BigDecimal.valueOf(value).stripTrailingZeros()
    return bd.scale() <= maxDecimals
}

fun parsePositiveDecimal(input: String, maxDecimals: Int = 3): Double? {
    val trimmed = input.trim().replace(',', '.')
    val value = trimmed.toDoubleOrNull() ?: return null
    if (!value.isFinite() || value <= 0.0) return null
    if (!hasValidDecimalScale(value, maxDecimals)) return null
    return value
}

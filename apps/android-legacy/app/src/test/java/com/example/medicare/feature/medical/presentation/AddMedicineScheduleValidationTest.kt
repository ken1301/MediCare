package com.example.medicare.feature.medical.presentation

import com.example.medicare.feature.dashboard.domain.model.Member

import com.example.medicare.feature.medical.data.remote.MedicineUnit
import com.example.medicare.feature.medical.formatQuantity
import com.example.medicare.feature.medical.hasValidDecimalScale
import com.example.medicare.feature.medical.parseMedicineUnit
import com.example.medicare.feature.medical.sanitizeDecimalInput
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AddMedicineScheduleValidationTest {
    private val today: LocalDate = LocalDate.of(2026, 6, 14)

    @Test
    fun `valid input with 0_5 TABLET returns no error`() {
        val error = validateMedicationScheduleInput(
            selectedMemberId = "12",
            selectedMedicineId = 34L,
            doseQuantity = 0.5,
            doseUnit = MedicineUnit.TABLET,
            dosage = "Uống nửa viên sau ăn sáng",
            frequencyValue = 1,
            startDate = today,
            endDate = today.plusDays(6),
            today = today,
        )

        assertNull(error)
    }

    @Test
    fun `valid input with 2_5 ML returns no error`() {
        val error = validateMedicationScheduleInput(
            selectedMemberId = "12",
            selectedMedicineId = 34L,
            doseQuantity = 2.5,
            doseUnit = MedicineUnit.ML,
            dosage = "Uống 2.5ml siro sau ăn",
            frequencyValue = 2,
            startDate = today,
            endDate = today.plusDays(6),
            today = today,
        )

        assertNull(error)
    }

    @Test
    fun `valid input with 3 decimal places returns no error`() {
        val error = validateMedicationScheduleInput(
            selectedMemberId = "12",
            selectedMedicineId = 34L,
            doseQuantity = 0.125,
            doseUnit = MedicineUnit.TABLET,
            dosage = "1/8 vien",
            frequencyValue = 1,
            startDate = today,
            endDate = today.plusDays(3),
            today = today,
        )

        assertNull(error)
    }

    @Test
    fun `zero doseQuantity is rejected`() {
        val error = validateMedicationScheduleInput(
            selectedMemberId = "12",
            selectedMedicineId = 34L,
            doseQuantity = 0.0,
            doseUnit = MedicineUnit.TABLET,
            dosage = "1 vien sau an",
            frequencyValue = 2,
            startDate = today,
            endDate = today.plusDays(6),
            today = today,
        )

        assertEquals("Liều lượng phải lớn hơn 0.", error)
    }

    @Test
    fun `negative doseQuantity is rejected`() {
        val error = validateMedicationScheduleInput(
            selectedMemberId = "12",
            selectedMedicineId = 34L,
            doseQuantity = -1.5,
            doseUnit = MedicineUnit.TABLET,
            dosage = "1 vien sau an",
            frequencyValue = 2,
            startDate = today,
            endDate = today.plusDays(6),
            today = today,
        )

        assertEquals("Liều lượng phải lớn hơn 0.", error)
    }

    @Test
    fun `null doseQuantity is rejected`() {
        val error = validateMedicationScheduleInput(
            selectedMemberId = "12",
            selectedMedicineId = 34L,
            doseQuantity = null,
            doseUnit = MedicineUnit.TABLET,
            dosage = "1 vien sau an",
            frequencyValue = 2,
            startDate = today,
            endDate = today.plusDays(6),
            today = today,
        )

        assertEquals("Liều lượng phải lớn hơn 0.", error)
    }

    @Test
    fun `doseQuantity with more than 3 decimals is rejected`() {
        val error = validateMedicationScheduleInput(
            selectedMemberId = "12",
            selectedMedicineId = 34L,
            doseQuantity = 0.1234,
            doseUnit = MedicineUnit.TABLET,
            dosage = "1 vien sau an",
            frequencyValue = 2,
            startDate = today,
            endDate = today.plusDays(6),
            today = today,
        )

        assertEquals("Liều lượng chỉ cho phép tối đa 3 chữ số thập phân.", error)
    }

    @Test
    fun `missing doseUnit is rejected`() {
        val error = validateMedicationScheduleInput(
            selectedMemberId = "12",
            selectedMedicineId = 34L,
            doseQuantity = 1.0,
            doseUnit = null,
            dosage = "1 vien sau an",
            frequencyValue = 2,
            startDate = today,
            endDate = today.plusDays(6),
            today = today,
        )

        assertEquals("Vui lòng chọn đơn vị liều dùng.", error)
    }

    @Test
    fun `blank dosage is rejected`() {
        val error = validateMedicationScheduleInput(
            selectedMemberId = "12",
            selectedMedicineId = 34L,
            doseQuantity = 1.0,
            doseUnit = MedicineUnit.TABLET,
            dosage = " ",
            frequencyValue = 2,
            startDate = today,
            endDate = today.plusDays(6),
            today = today,
        )

        assertEquals("Vui lòng nhập liều dùng.", error)
    }

    @Test
    fun `frequency outside supported slots is rejected`() {
        val error = validateMedicationScheduleInput(
            selectedMemberId = "12",
            selectedMedicineId = 34L,
            doseQuantity = 1.0,
            doseUnit = MedicineUnit.TABLET,
            dosage = "1 vien sau an",
            frequencyValue = 4,
            startDate = today,
            endDate = today.plusDays(6),
            today = today,
        )

        assertEquals("Số lần uống mỗi ngày chỉ hỗ trợ từ 1 đến 3 lần.", error)
    }

    @Test
    fun `past start date is rejected`() {
        val error = validateMedicationScheduleInput(
            selectedMemberId = "12",
            selectedMedicineId = 34L,
            doseQuantity = 1.0,
            doseUnit = MedicineUnit.TABLET,
            dosage = "1 vien sau an",
            frequencyValue = 1,
            startDate = today.minusDays(1),
            endDate = today.plusDays(6),
            today = today,
        )

        assertEquals("Ngày bắt đầu không được nằm trong quá khứ.", error)
    }

    @Test
    fun `end date before start date is rejected`() {
        val error = validateMedicationScheduleInput(
            selectedMemberId = "12",
            selectedMedicineId = 34L,
            doseQuantity = 1.0,
            doseUnit = MedicineUnit.TABLET,
            dosage = "1 vien sau an",
            frequencyValue = 1,
            startDate = today.plusDays(2),
            endDate = today.plusDays(1),
            today = today,
        )

        assertEquals("Ngày kết thúc không được trước ngày bắt đầu.", error)
    }

    @Test
    fun `invalid member id is rejected`() {
        val error = validateMedicationScheduleInput(
            selectedMemberId = "invalid_id",
            selectedMedicineId = 34L,
            doseQuantity = 1.0,
            doseUnit = MedicineUnit.TABLET,
            dosage = "1 vien sau an",
            frequencyValue = 1,
            startDate = today,
            endDate = today.plusDays(1),
            today = today,
        )

        assertEquals("Vui lòng chọn thành viên cần uống thuốc.", error)
    }

    @Test
    fun `invalid medicine id is rejected`() {
        val error = validateMedicationScheduleInput(
            selectedMemberId = "12",
            selectedMedicineId = 0L,
            doseQuantity = 1.0,
            doseUnit = MedicineUnit.TABLET,
            dosage = "1 vien sau an",
            frequencyValue = 1,
            startDate = today,
            endDate = today.plusDays(1),
            today = today,
        )

        assertEquals("Vui lòng chọn thuốc từ tủ thuốc.", error)
    }

    @Test
    fun `formatQuantity avoids unnecessary trailing zeros and formats decimal correctly`() {
        assertEquals("0", formatQuantity(0.0))
        assertEquals("1", formatQuantity(1.0))
        assertEquals("0.5", formatQuantity(0.5))
        assertEquals("2.5", formatQuantity(2.5))
        assertEquals("10", formatQuantity(10.0))
        assertEquals("0.125", formatQuantity(0.125))
    }

    @Test
    fun `sanitizeDecimalInput cleans text correctly`() {
        assertEquals("1", sanitizeDecimalInput("1"))
        assertEquals("1.5", sanitizeDecimalInput("1,5"))
        assertEquals("0.5", sanitizeDecimalInput("0.5"))
        assertEquals("1.2345", sanitizeDecimalInput("1.2345"))
        assertEquals("1.23", sanitizeDecimalInput("1.2.3"))
    }

    @Test
    fun `hasValidDecimalScale validates fraction digits`() {
        assertTrue(hasValidDecimalScale(0.5, 3))
        assertTrue(hasValidDecimalScale(2.5, 3))
        assertTrue(hasValidDecimalScale(1.0, 3))
        assertTrue(hasValidDecimalScale(0.125, 3))
        assertFalse(hasValidDecimalScale(0.1234, 3))
    }

    @Test
    fun `parseMedicineUnit parses standard Vietnamese and English names`() {
        assertEquals(MedicineUnit.TABLET, parseMedicineUnit("viên"))
        assertEquals(MedicineUnit.TABLET, parseMedicineUnit("vien"))
        assertEquals(MedicineUnit.CAPSULE, parseMedicineUnit("viên nang"))
        assertEquals(MedicineUnit.ML, parseMedicineUnit("ml"))
        assertEquals(MedicineUnit.DROP, parseMedicineUnit("giọt"))
        assertEquals(MedicineUnit.PUFF, parseMedicineUnit("nhát xịt"))
        assertEquals(MedicineUnit.SACHET, parseMedicineUnit("gói"))
        assertEquals(MedicineUnit.AMPOULE, parseMedicineUnit("ống"))
        assertEquals(MedicineUnit.VIAL, parseMedicineUnit("lọ"))
        assertEquals(MedicineUnit.TUBE, parseMedicineUnit("tuýp"))
        assertEquals(MedicineUnit.BOTTLE, parseMedicineUnit("chai"))
        assertEquals(MedicineUnit.PATCH, parseMedicineUnit("miếng dán"))
        assertEquals(MedicineUnit.DOSE, parseMedicineUnit("liều"))
    }
    @Test
    fun resolvesHealthProfileIdNotFamilyMemberId() {
        val member = Member(
            selectorId = "profile:900",
            memberId = 12L,
            userId = 44L,
            profileId = 900L,
            name = "Member",
        )

        assertEquals(900L, resolveMedicationProfileId(member))
    }

    @Test
    fun rejectsMissingOrNonPositiveHealthProfileId() {
        val missing = Member(
            selectorId = "member:12",
            memberId = 12L,
            userId = 44L,
            profileId = null,
            name = "Member",
        )
        val invalid = missing.copy(profileId = 0L)

        assertNull(resolveMedicationProfileId(missing))
        assertNull(resolveMedicationProfileId(invalid))
    }
}

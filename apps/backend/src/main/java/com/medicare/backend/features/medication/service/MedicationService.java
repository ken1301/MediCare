package com.medicare.backend.features.medication.service;

import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.features.medication.dto.request.CheckInMedicationRequest;
import com.medicare.backend.features.medication.dto.request.CreateMedicationRequest;
import com.medicare.backend.features.medication.dto.request.UpdateMedicationRequest;
import com.medicare.backend.features.medication.dto.response.MedicationLogResponse;
import com.medicare.backend.features.medication.dto.response.MedicationResponse;

import java.util.List;

public interface MedicationService {

    MedicationResponse createMedication(Long profileId, CreateMedicationRequest request);

    MedicationResponse updateMedication(Long medicationId, UpdateMedicationRequest request);

    void completeMedication(Long medicationId);

    void maintainOpenEndedMedicationSchedules();

    PageResponse<MedicationResponse> getMedicationsByProfile(Long profileId, org.springframework.data.domain.Pageable pageable);

    List<MedicationLogResponse> getMedicationsForToday(Long profileId);

    void checkInMedicationLog(Long logId, CheckInMedicationRequest request);

    void deleteMedication(Long id);
}

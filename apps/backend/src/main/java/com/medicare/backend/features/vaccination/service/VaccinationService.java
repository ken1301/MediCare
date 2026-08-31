package com.medicare.backend.features.vaccination.service;

import com.medicare.backend.features.vaccination.dto.request.AdministerDoseRequest;
import com.medicare.backend.features.vaccination.dto.request.CreateVaccinationRequest;
import com.medicare.backend.features.vaccination.dto.request.UpdateScheduledDoseRequest;
import com.medicare.backend.features.vaccination.dto.response.VaccinationRecordResponse;

import java.util.List;

public interface VaccinationService {

    VaccinationRecordResponse createVaccinationPlan(Long profileId, CreateVaccinationRequest request);

    VaccinationRecordResponse updateScheduledDose(Long doseId, UpdateScheduledDoseRequest request);

    VaccinationRecordResponse administerDose(Long doseId, AdministerDoseRequest request);

    List<VaccinationRecordResponse> getVaccinationHistory(Long profileId);
}

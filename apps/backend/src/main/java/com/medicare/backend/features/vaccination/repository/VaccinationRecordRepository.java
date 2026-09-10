package com.medicare.backend.features.vaccination.repository;

import com.medicare.backend.features.vaccination.entity.VaccinationRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface VaccinationRecordRepository extends JpaRepository<VaccinationRecord, Long> {
    List<VaccinationRecord> findAllByHealthProfileId(Long profileId);
    Page<VaccinationRecord> findPageByHealthProfileIdOrderByCreatedAtAscIdAsc(Long profileId, Pageable pageable);
    Optional<VaccinationRecord> findByHealthProfileIdAndVaccineNameIgnoreCase(Long profileId, String vaccineName);
}

package com.carenest.backend.features.growth.repository;

import com.carenest.backend.features.growth.entity.GrowthRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface GrowthRecordRepository extends JpaRepository<GrowthRecord, Long> {

    List<GrowthRecord> findByHealthProfileIdOrderByRecordDateDesc(Long healthProfileId);

    List<GrowthRecord> findByHealthProfileIdOrderByRecordDateAsc(Long healthProfileId);

    Optional<GrowthRecord> findByHealthProfileIdAndRecordDate(Long healthProfileId, java.time.LocalDate recordDate);

    Optional<GrowthRecord> findFirstByHealthProfileIdAndHeightCmIsNotNullOrderByRecordDateDesc(Long healthProfileId);

    Optional<GrowthRecord> findFirstByHealthProfileIdAndWeightKgIsNotNullOrderByRecordDateDesc(Long healthProfileId);
}

package com.medicare.backend.features.growth.repository;

import com.medicare.backend.features.growth.entity.GrowthRecord;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface GrowthRecordRepository extends JpaRepository<GrowthRecord, Long> {

    List<GrowthRecord> findByHealthProfileIdOrderByRecordDateDesc(Long healthProfileId);

    List<GrowthRecord> findByHealthProfileIdOrderByRecordDateDesc(Long healthProfileId, Pageable pageable);

    List<GrowthRecord> findByHealthProfileIdOrderByRecordDateAsc(Long healthProfileId);

    Optional<GrowthRecord> findByHealthProfileIdAndRecordDate(Long healthProfileId, java.time.LocalDate recordDate);

    Optional<GrowthRecord> findFirstByHealthProfileIdAndHeightCmIsNotNullOrderByRecordDateDesc(Long healthProfileId);

    Optional<GrowthRecord> findFirstByHealthProfileIdAndWeightKgIsNotNullOrderByRecordDateDesc(Long healthProfileId);
}

package com.medicare.backend.features.growth.repository;

import com.medicare.backend.features.growth.entity.GrowthRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface GrowthRecordRepository extends JpaRepository<GrowthRecord, Long> {

    List<GrowthRecord> findByHealthProfileIdOrderByRecordDateDescIdDesc(Long healthProfileId);

    Page<GrowthRecord> findByHealthProfileIdOrderByRecordDateDescIdDesc(Long healthProfileId, Pageable pageable);

    List<GrowthRecord> findByHealthProfileIdOrderByRecordDateAscIdAsc(Long healthProfileId);

    Page<GrowthRecord> findByHealthProfileIdOrderByRecordDateAscIdAsc(Long healthProfileId, Pageable pageable);

    Optional<GrowthRecord> findByHealthProfileIdAndRecordDate(Long healthProfileId, java.time.LocalDate recordDate);

    Optional<GrowthRecord> findFirstByHealthProfileIdAndHeightCmIsNotNullOrderByRecordDateDescIdDesc(Long healthProfileId);

    Optional<GrowthRecord> findFirstByHealthProfileIdAndWeightKgIsNotNullOrderByRecordDateDescIdDesc(Long healthProfileId);
    @Query("""
            SELECT growth FROM GrowthRecord growth
            WHERE growth.healthProfile.id IN :profileIds
              AND growth.heightCm IS NOT NULL
              AND NOT EXISTS (
                  SELECT newer.id FROM GrowthRecord newer
                  WHERE newer.healthProfile.id = growth.healthProfile.id
                    AND newer.heightCm IS NOT NULL
                    AND (newer.recordDate > growth.recordDate
                         OR (newer.recordDate = growth.recordDate AND newer.id > growth.id))
              )
            """)
    List<GrowthRecord> findLatestHeightByHealthProfileIds(@Param("profileIds") Collection<Long> profileIds);

    @Query("""
            SELECT growth FROM GrowthRecord growth
            WHERE growth.healthProfile.id IN :profileIds
              AND growth.weightKg IS NOT NULL
              AND NOT EXISTS (
                  SELECT newer.id FROM GrowthRecord newer
                  WHERE newer.healthProfile.id = growth.healthProfile.id
                    AND newer.weightKg IS NOT NULL
                    AND (newer.recordDate > growth.recordDate
                         OR (newer.recordDate = growth.recordDate AND newer.id > growth.id))
              )
            """)
    List<GrowthRecord> findLatestWeightByHealthProfileIds(@Param("profileIds") Collection<Long> profileIds);
}

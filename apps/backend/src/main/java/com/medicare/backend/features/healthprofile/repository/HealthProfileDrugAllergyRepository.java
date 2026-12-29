package com.medicare.backend.features.healthprofile.repository;

import com.medicare.backend.features.healthprofile.entity.HealthProfileDrugAllergy;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface HealthProfileDrugAllergyRepository extends JpaRepository<HealthProfileDrugAllergy, Long> {

    List<HealthProfileDrugAllergy> findAllByHealthProfileIdOrderByKindAscCatalogKeyAsc(Long healthProfileId);

    /** Runs immediately, so keeping an allergy in the next answer does not hit the unique key. */
    @Modifying(flushAutomatically = true)
    @Query("delete from HealthProfileDrugAllergy allergy where allergy.healthProfile.id = :profileId")
    void deleteAllForProfile(@Param("profileId") Long profileId);
}

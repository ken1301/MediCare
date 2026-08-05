package com.carenest.backend.features.cabinet.repository;

import com.carenest.backend.features.cabinet.entity.MedicineCabinet;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import jakarta.persistence.LockModeType;

import java.util.Optional;

@Repository
public interface MedicineCabinetRepository extends JpaRepository<MedicineCabinet, Long> {
    Optional<MedicineCabinet> findByFamilyId(Long familyId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT cabinet FROM MedicineCabinet cabinet WHERE cabinet.id = :cabinetId")
    Optional<MedicineCabinet> findByIdForUpdate(@Param("cabinetId") Long cabinetId);
}

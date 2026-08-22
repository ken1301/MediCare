package com.medicare.backend.features.cabinet.repository;

import com.medicare.backend.features.cabinet.entity.CabinetMedicine;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface CabinetMedicineRepository extends JpaRepository<CabinetMedicine, Long> {
    Optional<CabinetMedicine> findByCabinetIdAndMedicineNameIgnoreCase(Long cabinetId, String medicineName);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT cm FROM CabinetMedicine cm WHERE cm.id = :id")
    Optional<CabinetMedicine> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT cm FROM CabinetMedicine cm WHERE cm.cabinet.id = :cabinetId AND LOWER(cm.medicineName) = LOWER(:medicineName)")
    Optional<CabinetMedicine> findByCabinetIdAndMedicineNameIgnoreCaseForUpdate(
            @Param("cabinetId") Long cabinetId,
            @Param("medicineName") String medicineName);

    List<CabinetMedicine> findByCabinetId(Long cabinetId);

    List<CabinetMedicine> findByCabinetIdAndExpiryDateBefore(Long cabinetId, LocalDate date);

    List<CabinetMedicine> findByCabinetIdAndQuantityLessThanEqual(Long cabinetId, BigDecimal quantity);
}

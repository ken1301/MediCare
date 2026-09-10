package com.medicare.backend.features.cabinet.repository;

import com.medicare.backend.features.cabinet.entity.CabinetMedicine;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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

    @Query(value = """
            SELECT medicine
            FROM CabinetMedicine medicine
            WHERE medicine.cabinet.id = :cabinetId
            ORDER BY medicine.medicineName ASC, medicine.id ASC
            """,
            countQuery = """
            SELECT COUNT(medicine)
            FROM CabinetMedicine medicine
            WHERE medicine.cabinet.id = :cabinetId
            """)
    Page<CabinetMedicine> findPageByCabinetId(@Param("cabinetId") Long cabinetId, Pageable pageable);

    List<CabinetMedicine> findByCabinetIdAndExpiryDateBefore(Long cabinetId, LocalDate date);

    @Query(value = """
            SELECT medicine
            FROM CabinetMedicine medicine
            WHERE medicine.cabinet.id = :cabinetId
              AND medicine.expiryDate < :date
            ORDER BY medicine.expiryDate ASC, medicine.id ASC
            """,
            countQuery = """
            SELECT COUNT(medicine)
            FROM CabinetMedicine medicine
            WHERE medicine.cabinet.id = :cabinetId
              AND medicine.expiryDate < :date
            """)
    Page<CabinetMedicine> findExpiredPageByCabinetId(
            @Param("cabinetId") Long cabinetId,
            @Param("date") LocalDate date,
            Pageable pageable);

    List<CabinetMedicine> findByCabinetIdAndQuantityLessThanEqual(Long cabinetId, BigDecimal quantity);

    @Query(value = """
            SELECT medicine
            FROM CabinetMedicine medicine
            WHERE medicine.cabinet.id = :cabinetId
              AND medicine.quantity <= :quantity
            ORDER BY medicine.quantity ASC, medicine.id ASC
            """,
            countQuery = """
            SELECT COUNT(medicine)
            FROM CabinetMedicine medicine
            WHERE medicine.cabinet.id = :cabinetId
              AND medicine.quantity <= :quantity
            """)
    Page<CabinetMedicine> findLowStockPageByCabinetId(
            @Param("cabinetId") Long cabinetId,
            @Param("quantity") BigDecimal quantity,
            Pageable pageable);
}

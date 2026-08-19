package com.carenest.backend.features.cabinet.mapper;

import com.carenest.backend.features.cabinet.dto.response.CabinetMedicineResponse;
import com.carenest.backend.features.cabinet.dto.response.MedicineCabinetResponse;
import com.carenest.backend.features.cabinet.entity.CabinetMedicine;
import com.carenest.backend.features.cabinet.entity.MedicineCabinet;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import java.time.LocalDate;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface CabinetMapper {

    java.time.ZoneId BUSINESS_ZONE = java.time.ZoneId.of("Asia/Ho_Chi_Minh");

    @Mapping(source = "family.id", target = "familyId")
    @Mapping(target = "medicines", ignore = true)
    MedicineCabinetResponse toCabinetResponse(MedicineCabinet cabinet);

    @Mapping(target = "isExpired", expression = "java(medicine.getExpiryDate() != null && medicine.getExpiryDate().isBefore(java.time.LocalDate.now(BUSINESS_ZONE)))")
    @Mapping(target = "isExpiring", expression = "java(medicine.getExpiryDate() != null && !medicine.getExpiryDate().isBefore(java.time.LocalDate.now(BUSINESS_ZONE)) && medicine.getExpiryDate().isBefore(java.time.LocalDate.now(BUSINESS_ZONE).plusDays(30)))")
    @Mapping(target = "isLowStock", expression = "java(medicine.getQuantity() != null && medicine.getQuantity().compareTo(new java.math.BigDecimal(\"5\")) <= 0)")
    CabinetMedicineResponse toMedicineResponse(CabinetMedicine medicine);
}

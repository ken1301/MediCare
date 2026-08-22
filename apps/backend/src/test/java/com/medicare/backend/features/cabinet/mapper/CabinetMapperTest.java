package com.medicare.backend.features.cabinet.mapper;

import com.medicare.backend.features.cabinet.dto.response.CabinetMedicineResponse;
import com.medicare.backend.features.cabinet.entity.CabinetMedicine;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.TimeZone;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mapstruct.factory.Mappers.getMapper;

class CabinetMapperTest {

    private final CabinetMapper mapper = getMapper(CabinetMapper.class);

    @Test
    void expiryFlagsUseVietnamBusinessDateWhenJvmIsUtc() {
        LocalDate businessToday = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        CabinetMedicine medicine = CabinetMedicine.builder()
                .medicineName("Test medicine")
                .quantity(new java.math.BigDecimal("3"))
                .expiryDate(businessToday.minusDays(1))
                .build();

        TimeZone originalTimeZone = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
            CabinetMedicineResponse response = mapper.toMedicineResponse(medicine);
            assertTrue(response.isExpired());
            assertFalse(response.isExpiring());
        } finally {
            TimeZone.setDefault(originalTimeZone);
        }
    }
}

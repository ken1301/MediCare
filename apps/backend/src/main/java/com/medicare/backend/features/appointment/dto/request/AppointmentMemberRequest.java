package com.medicare.backend.features.appointment.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AppointmentMemberRequest {

    @NotNull(message = "Vui lòng chọn hồ sơ sức khỏe")
    @Positive(message = "Mã hồ sơ sức khỏe phải là số dương")
    private Long healthProfileId;
}

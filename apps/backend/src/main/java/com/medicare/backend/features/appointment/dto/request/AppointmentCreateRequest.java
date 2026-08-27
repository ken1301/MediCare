package com.medicare.backend.features.appointment.dto.request;

import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AppointmentCreateRequest {

    @NotNull(message = "Vui lòng chọn hồ sơ sức khỏe")
    @Positive(message = "Mã hồ sơ sức khỏe phải là số dương")
    private Long healthProfileId;

    @Size(max = 200, message = "Tên bác sĩ không được vượt quá 200 ký tự")
    private String doctorName;

    @Size(max = 200, message = "Tên bệnh viện không được vượt quá 200 ký tự")
    private String hospitalName;

    @Size(max = 500, message = "Địa chỉ không được vượt quá 500 ký tự")
    private String address;

    @NotNull(message = "Vui lòng chọn ngày khám")
    @FutureOrPresent(message = "Ngày khám không được nằm trong quá khứ")
    private Instant appointmentDate;

    @Size(max = 2000, message = "Ghi chú không được vượt quá 2000 ký tự")
    private String notes;
}

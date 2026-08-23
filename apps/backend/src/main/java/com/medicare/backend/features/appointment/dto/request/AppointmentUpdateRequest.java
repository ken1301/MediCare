package com.medicare.backend.features.appointment.dto.request;

import jakarta.validation.constraints.FutureOrPresent;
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
public class AppointmentUpdateRequest {

    @Size(max = 200, message = "Tên bác sĩ không được vượt quá 200 ký tự")
    private String doctorName;

    @Size(max = 200, message = "Tên bệnh viện không được vượt quá 200 ký tự")
    private String hospitalName;

    @Size(max = 500, message = "Địa chỉ không được vượt quá 500 ký tự")
    private String address;

    @FutureOrPresent(message = "Ngày khám không được nằm trong quá khứ")
    private Instant appointmentDate;

    @Size(max = 2000, message = "Ghi chú không được vượt quá 2000 ký tự")
    private String notes;
}

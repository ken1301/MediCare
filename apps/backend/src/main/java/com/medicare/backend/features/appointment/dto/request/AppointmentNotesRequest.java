package com.medicare.backend.features.appointment.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AppointmentNotesRequest {

    @NotBlank(message = "Ghi chú kết quả không được để trống")
    @Size(max = 4000, message = "Ghi chú kết quả không được vượt quá 4000 ký tự")
    private String resultNotes;
}

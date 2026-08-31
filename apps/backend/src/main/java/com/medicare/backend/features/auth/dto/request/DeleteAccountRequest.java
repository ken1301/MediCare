package com.medicare.backend.features.auth.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class DeleteAccountRequest {

    @NotBlank(message = "Type DELETE to confirm account deletion")
    @Pattern(regexp = "DELETE", message = "Confirmation must be DELETE")
    private String confirmation;

    @Size(max = 128, message = "Password is too long")
    private String password;
}

package com.medicare.backend.features.family.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
public class TransferOwnershipRequest {
    @NotNull(message = "Thành viên nhận quyền sở hữu không được để trống")
    @Positive(message = "Mã thành viên nhận quyền sở hữu không hợp lệ")
    private Long targetMemberId;
}

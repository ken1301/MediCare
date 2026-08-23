package com.medicare.backend.features.community.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CreateGroupCreationRequest {
    @NotBlank
    @Size(max = 120, message = "Tên nhóm không được vượt quá 120 ký tự")
    private String name;

    @NotBlank
    @Size(max = 255, message = "Mô tả ngắn không được vượt quá 255 ký tự")
    private String shortDescription;

    @NotBlank
    private String detailedPurpose;

    @NotBlank
    @Size(max = 80, message = "Danh mục không được vượt quá 80 ký tự")
    private String category;

    @Size(max = 1000, message = "Đường dẫn ảnh bìa không được vượt quá 1000 ký tự")
    private String coverImageUrl;

    @NotBlank
    @Size(max = 40, message = "Loại nhóm không được vượt quá 40 ký tự")
    private String groupType;

    @Size(max = 120, message = "Mục đích kiểm duyệt không được vượt quá 120 ký tự")
    private String moderationIntent;

    private String communityRules;
}

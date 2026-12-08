package com.medicare.backend.features.community.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CreateArticleRequest {

    @NotBlank(message = "Vui lòng nhập tiêu đề")
    @Size(max = 200, message = "Tiêu đề không được vượt quá 200 ký tự")
    private String title;

    @NotBlank(message = "Vui lòng nhập nội dung")
    @Size(max = 20000, message = "Nội dung bài viết không được vượt quá 20000 ký tự")
    private String content;

    @Size(max = 500, message = "Thẻ không được vượt quá 500 ký tự")
    private String tags;

    @Size(max = 1000, message = "Đường dẫn ảnh không được vượt quá 1000 ký tự")
    private String imageUrl;

    /**
     * Ordered images uploaded through /media/upload?category=articles. When sent,
     * it replaces imageUrl and the first entry becomes the cover.
     */
    @Size(max = 6, message = "Mỗi bài viết có tối đa 6 ảnh")
    private java.util.List<@Size(max = 1000, message = "Đường dẫn ảnh không được vượt quá 1000 ký tự") String> imageUrls;
}

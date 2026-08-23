package com.medicare.backend.features.community.dto.request;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GroupCreationRequestValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void fixedWidthFieldsRejectOversizedValues() {
        CreateGroupCreationRequest request = validRequest();
        request.setName("n".repeat(121));
        request.setShortDescription("s".repeat(256));
        request.setCategory("c".repeat(81));
        request.setCoverImageUrl("u".repeat(1001));
        request.setGroupType("g".repeat(41));
        request.setModerationIntent("m".repeat(121));

        Set<ConstraintViolation<CreateGroupCreationRequest>> violations = validator.validate(request);

        assertHasViolation(violations, "name", "Tên nhóm không được vượt quá 120 ký tự");
        assertHasViolation(violations, "shortDescription", "Mô tả ngắn không được vượt quá 255 ký tự");
        assertHasViolation(violations, "category", "Danh mục không được vượt quá 80 ký tự");
        assertHasViolation(violations, "coverImageUrl", "Đường dẫn ảnh bìa không được vượt quá 1000 ký tự");
        assertHasViolation(violations, "groupType", "Loại nhóm không được vượt quá 40 ký tự");
        assertHasViolation(violations, "moderationIntent", "Mục đích kiểm duyệt không được vượt quá 120 ký tự");
    }

    @Test
    void fixedWidthFieldBoundariesAreAccepted() {
        CreateGroupCreationRequest request = validRequest();
        request.setName("n".repeat(120));
        request.setShortDescription("s".repeat(255));
        request.setCategory("c".repeat(80));
        request.setCoverImageUrl("u".repeat(1000));
        request.setGroupType("g".repeat(40));
        request.setModerationIntent("m".repeat(120));

        assertTrue(validator.validate(request).isEmpty());
    }

    private static CreateGroupCreationRequest validRequest() {
        CreateGroupCreationRequest request = new CreateGroupCreationRequest();
        request.setName("Family health");
        request.setShortDescription("Short description");
        request.setDetailedPurpose("Detailed purpose");
        request.setCategory("General");
        request.setCoverImageUrl("https://example.com/cover.png");
        request.setGroupType("COMMUNITY");
        request.setModerationIntent("Review health content");
        return request;
    }

    private static void assertHasViolation(Set<? extends ConstraintViolation<?>> violations,
                                           String property,
                                           String message) {
        assertFalse(violations.stream().noneMatch(violation ->
                violation.getPropertyPath().toString().equals(property)
                        && violation.getMessage().equals(message)));
    }
}

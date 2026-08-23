package com.medicare.backend.features.community.dto.request;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommunityRequestValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void groupPostCommentRejectsOversizedContent() {
        CreateGroupPostCommentRequest request = new CreateGroupPostCommentRequest();
        request.setContent("c".repeat(2001));

        Set<ConstraintViolation<CreateGroupPostCommentRequest>> violations = validator.validate(request);

        assertHasViolation(violations, "content", "Bình luận không được vượt quá 2000 ký tự");
    }

    @Test
    void articleRejectsOversizedContent() {
        CreateArticleRequest request = new CreateArticleRequest();
        request.setContent("a".repeat(20001));

        Set<ConstraintViolation<CreateArticleRequest>> violations = validator.validate(request);

        assertHasViolation(violations, "content", "Nội dung bài viết không được vượt quá 20000 ký tự");
    }

    @Test
    void communityContentBoundariesAreAccepted() {
        CreateGroupPostCommentRequest comment = new CreateGroupPostCommentRequest();
        comment.setContent("c".repeat(2000));
        CreateArticleRequest article = new CreateArticleRequest();
        article.setContent("a".repeat(20000));

        assertTrue(validator.validate(comment).stream()
                .noneMatch(violation -> violation.getPropertyPath().toString().equals("content")));
        assertTrue(validator.validate(article).stream()
                .noneMatch(violation -> violation.getPropertyPath().toString().equals("content")));
    }

    private static void assertHasViolation(Set<? extends ConstraintViolation<?>> violations,
                                           String property,
                                           String message) {
        assertFalse(violations.stream().noneMatch(violation ->
                violation.getPropertyPath().toString().equals(property)
                        && violation.getMessage().equals(message)));
    }
}

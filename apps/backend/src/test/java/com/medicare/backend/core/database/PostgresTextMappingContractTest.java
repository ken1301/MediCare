package com.medicare.backend.core.database;

import com.medicare.backend.features.community.entity.Article;
import com.medicare.backend.features.community.entity.ArticleComment;
import com.medicare.backend.features.community.entity.GroupCreationAuditLog;
import com.medicare.backend.features.community.entity.GroupCreationRequest;
import com.medicare.backend.features.community.entity.GroupPost;
import com.medicare.backend.features.community.entity.GroupPostComment;
import com.medicare.backend.features.doctorverification.entity.DoctorVerification;
import jakarta.persistence.Column;
import jakarta.persistence.Lob;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PostgresTextMappingContractTest {

    private static final List<TextField> TEXT_FIELDS = List.of(
            new TextField(Article.class, "content"),
            new TextField(ArticleComment.class, "content"),
            new TextField(GroupPost.class, "content"),
            new TextField(GroupPostComment.class, "content"),
            new TextField(GroupCreationRequest.class, "detailedPurpose"),
            new TextField(GroupCreationRequest.class, "communityRules"),
            new TextField(GroupCreationRequest.class, "rejectionReason"),
            new TextField(GroupCreationAuditLog.class, "note"),
            new TextField(DoctorVerification.class, "rejectionReason")
    );

    @Test
    void textBackedStringsAvoidLobOidMapping() throws NoSuchFieldException {
        for (TextField textField : TEXT_FIELDS) {
            Field field = textField.entityType().getDeclaredField(textField.fieldName());
            Column column = field.getAnnotation(Column.class);

            assertNotNull(column, () -> textField + " must declare an explicit column mapping");
            assertTrue(column.columnDefinition().equalsIgnoreCase("TEXT"),
                    () -> textField + " must map to PostgreSQL TEXT");
            assertFalse(field.isAnnotationPresent(Lob.class),
                    () -> textField + " must not map PostgreSQL TEXT as an OID LOB");
        }
    }

    private record TextField(Class<?> entityType, String fieldName) {
    }
}

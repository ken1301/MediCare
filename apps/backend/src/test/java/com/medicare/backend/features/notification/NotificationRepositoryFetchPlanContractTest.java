package com.medicare.backend.features.notification;

import com.medicare.backend.features.notification.repository.NotificationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NotificationRepositoryFetchPlanContractTest {

    @Test
    void unfilteredNotificationsFetchUserForResponseMapping() throws NoSuchMethodException {
        assertFetchesUser(NotificationRepository.class.getMethod(
                "findByUserIdOrderByCreatedAtDescIdDesc", Long.class, Pageable.class));
    }

    @Test
    void typedNotificationsFetchUserForResponseMapping() throws NoSuchMethodException {
        assertFetchesUser(NotificationRepository.class.getMethod(
                "findByUserIdAndTypeOrderByCreatedAtDescIdDesc",
                Long.class,
                com.medicare.backend.features.notification.enums.NotificationType.class,
                Pageable.class));
    }

    private void assertFetchesUser(Method method) {
        EntityGraph graph = method.getAnnotation(EntityGraph.class);
        assertNotNull(graph);
        assertTrue(Arrays.asList(graph.attributePaths()).contains("user"));
    }
}
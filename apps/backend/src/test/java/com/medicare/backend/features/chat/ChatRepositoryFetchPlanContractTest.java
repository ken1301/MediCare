package com.medicare.backend.features.chat;

import com.medicare.backend.features.booking.repository.ConsultationMessageRepository;
import com.medicare.backend.features.chat.repository.ChatMessageRepository;
import com.medicare.backend.features.chat.repository.GroupChatMessageRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.domain.Pageable;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatRepositoryFetchPlanContractTest {

    @Test
    void familyChatHistoryFetchesSenders() throws NoSuchMethodException {
        assertFetchesSender(ChatMessageRepository.class.getMethod(
                "findByFamilyId", Long.class, Pageable.class));
    }

    @Test
    void groupChatHistoryFetchesSenders() throws NoSuchMethodException {
        assertFetchesSender(GroupChatMessageRepository.class.getMethod(
                "findByGroupId", Long.class, Pageable.class));
    }

    @Test
    void consultationHistoryFetchesSenders() throws NoSuchMethodException {
        assertFetchesSender(ConsultationMessageRepository.class.getMethod(
                "findAllByThreadIdOrderByCreatedAtAscIdAsc", Long.class));
    }

    private void assertFetchesSender(Method method) {
        EntityGraph graph = method.getAnnotation(EntityGraph.class);
        assertNotNull(graph, method.getName() + " must fetch sender for response mapping");
        assertTrue(Arrays.asList(graph.attributePaths()).contains("sender"));
    }
}
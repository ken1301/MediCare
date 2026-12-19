package com.medicare.backend.features.aichat.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KnowledgeRetrieverTest {

    private final KnowledgeRetriever retriever =
            new KnowledgeRetriever(new AiChatKnowledgeBase(new ObjectMapper()));

    @Test
    void feverQuestionAboutAChildFindsTheChildFeverEntryFirst() {
        List<KnowledgeEntry> found = retriever.retrieve("Bé nhà tôi bị sốt từ tối qua");
        assertEquals("kb:fever-child", found.get(0).ref());
    }

    @Test
    void diarrhoeaFindsRehydration() {
        assertTrue(retriever.retrieve("Con bị tiêu chảy mấy lần rồi").stream()
                .anyMatch(entry -> entry.ref().equals("kb:diarrhoea-rehydration")));
    }

    @Test
    void unrelatedQuestionFindsNothing() {
        assertTrue(retriever.retrieve("Thời tiết hôm nay thế nào?").isEmpty());
    }

    @Test
    void neverReturnsMoreThanThree() {
        assertTrue(retriever.retrieve(
                "sốt ho tiêu chảy nôn đau đầu đau bụng phát ban dị ứng huyết áp tiểu đường tiêm chủng").size() <= 3);
    }

    @Test
    void blankQuestionFindsNothing() {
        assertTrue(retriever.retrieve(" ").isEmpty());
    }
}

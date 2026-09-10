package com.medicare.backend.features.community;

import com.medicare.backend.features.community.repository.ArticleCommentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.EntityGraph;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class CommunityCommentFetchPlanContractTest {

    @Test
    void articleCommentList_fetchesAuthorAndArticleForResponseMapping() throws NoSuchMethodException {
        Method method = ArticleCommentRepository.class.getMethod(
                "findAllByArticleIdOrderByCreatedAtAsc", Long.class);
        EntityGraph graph = method.getAnnotation(EntityGraph.class);

        assertNotNull(graph, "Article comment list must declare an explicit fetch plan");
        assertArrayEquals(new String[]{"author", "article"}, graph.attributePaths());
    }

    @Test
    void articleCommentPage_fetchesAuthorAndArticleForResponseMapping() throws NoSuchMethodException {
        Method method = ArticleCommentRepository.class.getMethod(
                "findPageByArticleIdOrderByCreatedAtAsc", Long.class, org.springframework.data.domain.Pageable.class);
        EntityGraph graph = method.getAnnotation(EntityGraph.class);

        assertNotNull(graph);
        assertArrayEquals(new String[]{"author", "article"}, graph.attributePaths());
    }
}

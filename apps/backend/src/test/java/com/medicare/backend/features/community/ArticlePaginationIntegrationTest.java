package com.medicare.backend.features.community;

import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.community.entity.Article;
import com.medicare.backend.features.community.entity.ArticleComment;
import com.medicare.backend.features.community.repository.ArticleCommentRepository;
import com.medicare.backend.features.community.repository.ArticleRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.datasource.url=${test.datasource.url:jdbc:h2:mem:article-pagination;MODE=PostgreSQL;DB_CLOSE_DELAY=-1}",
        "spring.datasource.driver-class-name=${test.datasource.driver:org.h2.Driver}",
        "spring.datasource.username=${test.datasource.username:sa}",
        "spring.datasource.password=${test.datasource.password:}",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.database-platform=${test.jpa.database-platform:org.hibernate.dialect.H2Dialect}",
        "spring.jpa.properties.hibernate.dialect=${test.hibernate.dialect:org.hibernate.dialect.H2Dialect}",
        "spring.flyway.enabled=false",
        "spring.data.redis.repositories.enabled=false",
        "app.jwt.secret=test-secret-that-is-long-enough-for-hmac-signing"
})
class ArticlePaginationIntegrationTest {

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private ArticleRepository articleRepository;

    @Autowired
    private ArticleCommentRepository articleCommentRepository;

    @Test
    @Transactional
    void articleFeedAndCommentsPageAtDatabaseBoundary() {
        User author = persistUser("article-author@example.com", "Article Author");
        Article first = persistArticle(author, "Article 1");
        Article second = persistArticle(author, "Article 2");
        Article third = persistArticle(author, "Article 3");
        entityManager.persist(ArticleComment.builder()
                .article(first)
                .author(author)
                .content("Comment 1")
                .build());
        entityManager.persist(ArticleComment.builder()
                .article(first)
                .author(author)
                .content("Comment 2")
                .build());
        entityManager.flush();
        entityManager.clear();

        Page<Article> articlePage = articleRepository.findAllByOrderByCreatedAtDescIdDesc(PageRequest.of(0, 2));
        Page<ArticleComment> commentPage = articleCommentRepository.findPageByArticleIdOrderByCreatedAtAsc(
                first.getId(),
                PageRequest.of(0, 1)
        );

        assertThat(articlePage.getContent()).hasSize(2);
        assertThat(articlePage.getTotalElements()).isEqualTo(3);
        assertThat(articlePage.getTotalPages()).isEqualTo(2);
        assertThat(commentPage.getContent()).hasSize(1);
        assertThat(commentPage.getTotalElements()).isEqualTo(2);
        assertThat(commentPage.getContent().get(0).getAuthor().getFullName()).isEqualTo("Article Author");
    }

    private User persistUser(String email, String fullName) {
        User user = User.builder()
                .email(email)
                .fullName(fullName)
                .role(Role.USER)
                .build();
        entityManager.persist(user);
        return user;
    }

    private Article persistArticle(User author, String title) {
        Article article = Article.builder()
                .title(title)
                .content(title + " content")
                .author(author)
                .build();
        entityManager.persist(article);
        return article;
    }
}

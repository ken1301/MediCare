package com.medicare.backend.features.community.repository;

import com.medicare.backend.features.community.entity.ArticleLike;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ArticleLikeRepository extends JpaRepository<ArticleLike, Long> {

    interface ArticleCountProjection {
        Long getArticleId();
        Long getCount();
    }

    long countByArticleId(Long articleId);

    @Query("select l.article.id as articleId, count(l.id) as count from ArticleLike l where l.article.id in :articleIds group by l.article.id")
    List<ArticleCountProjection> countByArticleIdIn(@Param("articleIds") Collection<Long> articleIds);

    @Query("select l.article.id from ArticleLike l where l.article.id in :articleIds and l.user.id = :userId")
    List<Long> findArticleIdsLikedByUser(@Param("articleIds") Collection<Long> articleIds, @Param("userId") Long userId);

    boolean existsByArticleIdAndUserId(Long articleId, Long userId);

    Optional<ArticleLike> findByArticleIdAndUserId(Long articleId, Long userId);
}


package com.medicare.backend.features.community.repository;

import com.medicare.backend.features.community.entity.ArticleImage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface ArticleImageRepository extends JpaRepository<ArticleImage, Long> {

    /** Images of a feed page in one query, ordered for rendering. */
    @Query("select i from ArticleImage i where i.article.id in :articleIds order by i.article.id, i.sortOrder")
    List<ArticleImage> findAllByArticleIdIn(@Param("articleIds") Collection<Long> articleIds);
}

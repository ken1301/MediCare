package com.medicare.backend.features.community.repository;

import com.medicare.backend.features.community.entity.Article;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ArticleRepository extends JpaRepository<Article, Long> {
    @EntityGraph(attributePaths = "author")
    List<Article> findTop100ByOrderByCreatedAtDesc();
}


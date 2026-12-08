package com.medicare.backend.features.community.repository;

import com.medicare.backend.features.community.entity.ArticleCommentLike;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ArticleCommentLikeRepository extends JpaRepository<ArticleCommentLike, Long> {

    interface CommentCountProjection {
        Long getCommentId();
        Long getCount();
    }

    long countByCommentId(Long commentId);

    @Query("select l.comment.id as commentId, count(l.id) as count from ArticleCommentLike l where l.comment.id in :commentIds group by l.comment.id")
    List<CommentCountProjection> countByCommentIdIn(@Param("commentIds") Collection<Long> commentIds);

    @Query("select l.comment.id from ArticleCommentLike l where l.comment.id in :commentIds and l.user.id = :userId")
    List<Long> findCommentIdsLikedByUser(@Param("commentIds") Collection<Long> commentIds, @Param("userId") Long userId);

    Optional<ArticleCommentLike> findByCommentIdAndUserId(Long commentId, Long userId);
}

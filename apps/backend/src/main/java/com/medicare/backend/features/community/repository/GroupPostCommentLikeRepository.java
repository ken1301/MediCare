package com.medicare.backend.features.community.repository;

import com.medicare.backend.features.community.entity.GroupPostCommentLike;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface GroupPostCommentLikeRepository extends JpaRepository<GroupPostCommentLike, Long> {

    /** Hearts of one page of comments, and whether the viewer gave each one, in a single query. */
    interface CommentLikeSummary {
        Long getCommentId();
        Long getCount();
        Long getLikedByViewer();
    }

    long countByCommentId(Long commentId);

    @Query("""
            select l.comment.id as commentId,
                   count(l.id) as count,
                   sum(case when l.user.id = :userId then 1 else 0 end) as likedByViewer
            from GroupPostCommentLike l
            where l.comment.id in :commentIds
            group by l.comment.id
            """)
    List<CommentLikeSummary> summarizeByCommentIdIn(
            @Param("commentIds") Collection<Long> commentIds, @Param("userId") Long userId);

    Optional<GroupPostCommentLike> findByCommentIdAndUserId(Long commentId, Long userId);

    /** Hearts must go before their comments when a group post is hard-deleted. */
    @Modifying
    @Query("delete from GroupPostCommentLike l where l.comment.id in :commentIds")
    void deleteAllByCommentIdIn(@Param("commentIds") Collection<Long> commentIds);
}

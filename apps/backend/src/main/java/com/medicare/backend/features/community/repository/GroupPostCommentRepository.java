package com.medicare.backend.features.community.repository;

import com.medicare.backend.features.community.entity.GroupPostComment;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface GroupPostCommentRepository extends JpaRepository<GroupPostComment, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select comment from GroupPostComment comment join fetch comment.groupPost post join fetch post.chatGroup where comment.id = :commentId")
    java.util.Optional<GroupPostComment> findByIdForUpdate(@Param("commentId") Long commentId);
    @Query(
            value = """
                    SELECT c FROM GroupPostComment c
                    JOIN FETCH c.author
                    JOIN FETCH c.groupPost
                    WHERE c.groupPost.id = :groupPostId
                      AND c.deletedAt IS NULL
                    ORDER BY c.createdAt DESC, c.id DESC
                    """,
            countQuery = """
                    SELECT COUNT(c) FROM GroupPostComment c
                    WHERE c.groupPost.id = :groupPostId
                      AND c.deletedAt IS NULL
                    """
    )
    Page<GroupPostComment> findByGroupPostIdOrderByCreatedAtDesc(@Param("groupPostId") Long groupPostId, Pageable pageable);
    long countByGroupPostIdAndDeletedAtIsNull(Long groupPostId);

    @Query("select c.groupPost.id as postId, count(c.id) as count from GroupPostComment c where c.groupPost.id in :postIds and c.deletedAt is null group by c.groupPost.id")
    List<GroupPostCountProjection> countByGroupPostIdIn(@Param("postIds") Collection<Long> postIds);
    List<GroupPostComment> findAllByGroupPostId(Long groupPostId);
    void deleteAllByGroupPostId(Long groupPostId);
}

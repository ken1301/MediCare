package com.medicare.backend.features.community.repository;

import com.medicare.backend.features.community.entity.GroupPost;
import com.medicare.backend.features.community.enums.PostStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.Optional;
import java.util.List;

@Repository
public interface GroupPostRepository extends JpaRepository<GroupPost, Long> {
    Page<GroupPost> findAllByChatGroupIdAndDeletedAtIsNullOrderByCreatedAtDescIdDesc(Long chatGroupId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select post from GroupPost post join fetch post.chatGroup where post.id = :postId")
    Optional<GroupPost> findByIdForUpdate(@Param("postId") Long postId);

    @Query(
            value = """
                    SELECT post FROM GroupPost post
                    JOIN FETCH post.author
                    JOIN FETCH post.chatGroup
                    LEFT JOIN FETCH post.replyToPost
                    WHERE post.chatGroup.id = :chatGroupId AND post.status = :status AND post.deletedAt IS NULL
                    ORDER BY post.createdAt DESC, post.id DESC
                    """,
            countQuery = """
                    SELECT COUNT(post) FROM GroupPost post
                    WHERE post.chatGroup.id = :chatGroupId AND post.status = :status AND post.deletedAt IS NULL
                    """
    )
    Page<GroupPost> findAllByChatGroupIdAndStatusOrderByCreatedAtDesc(
            @Param("chatGroupId") Long chatGroupId,
            @Param("status") PostStatus status,
            Pageable pageable
    );

    @Query(
            value = """
                    SELECT post FROM GroupPost post
                    JOIN FETCH post.author
                    JOIN FETCH post.chatGroup
                    LEFT JOIN FETCH post.replyToPost
                    WHERE post.chatGroup.id = :chatGroupId AND post.author.id = :authorId AND post.deletedAt IS NULL
                    ORDER BY post.createdAt DESC, post.id DESC
                    """,
            countQuery = """
                    SELECT COUNT(post) FROM GroupPost post
                    WHERE post.chatGroup.id = :chatGroupId AND post.author.id = :authorId AND post.deletedAt IS NULL
                    """
    )
    Page<GroupPost> findAllByChatGroupIdAndAuthorIdOrderByCreatedAtDesc(
            @Param("chatGroupId") Long chatGroupId,
            @Param("authorId") Long authorId,
            Pageable pageable
    );

    Optional<GroupPost> findFirstByChatGroupIdAndStatusAndDeletedAtIsNullOrderByCreatedAtDescIdDesc(
            Long chatGroupId, PostStatus status);

    @Query("""
            select post from GroupPost post
            join fetch post.chatGroup
            where post.chatGroup.id in :groupIds and post.status = :status and post.deletedAt is null
              and not exists (
                  select newer.id from GroupPost newer
                  where newer.chatGroup.id = post.chatGroup.id
                    and newer.status = :status and newer.deletedAt is null
                    and (newer.createdAt > post.createdAt
                         or (newer.createdAt = post.createdAt and newer.id > post.id))
              )
            """)
    List<GroupPost> findLatestByChatGroupIdIn(@Param("groupIds") java.util.Collection<Long> groupIds,
                                               @Param("status") PostStatus status);

    @Modifying
    @Query("""
            UPDATE GroupPost post
            SET post.replyToPost = NULL
            WHERE post.chatGroup.id = :chatGroupId
            """)
    void clearRepliesByChatGroupId(@Param("chatGroupId") Long chatGroupId);

    @Modifying
    @Query("""
            UPDATE GroupPost post
            SET post.replyToPost = NULL
            WHERE post.replyToPost.id = :postId
            """)
    void clearRepliesByPostId(@Param("postId") Long postId);

    @Modifying
    @Query("DELETE FROM GroupPost post WHERE post.chatGroup.id = :chatGroupId")
    void deleteAllByChatGroupId(@Param("chatGroupId") Long chatGroupId);
}

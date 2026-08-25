package com.medicare.backend.features.community.repository;

import com.medicare.backend.features.community.entity.GroupPostLike;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface GroupPostLikeRepository extends JpaRepository<GroupPostLike, Long> {
    long countByGroupPostId(Long groupPostId);

    @Query("select l.groupPost.id as postId, count(l.id) as count from GroupPostLike l where l.groupPost.id in :postIds group by l.groupPost.id")
    List<GroupPostCountProjection> countByGroupPostIdIn(@Param("postIds") Collection<Long> postIds);

    @Query("select l.groupPost.id from GroupPostLike l where l.groupPost.id in :postIds and l.user.id = :userId")
    List<Long> findGroupPostIdsLikedByUser(@Param("postIds") Collection<Long> postIds, @Param("userId") Long userId);
    boolean existsByGroupPostIdAndUserId(Long groupPostId, Long userId);
    Optional<GroupPostLike> findByGroupPostIdAndUserId(Long groupPostId, Long userId);
    void deleteAllByGroupPostId(Long groupPostId);
}

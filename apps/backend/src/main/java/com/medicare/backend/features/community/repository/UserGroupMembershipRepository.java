package com.medicare.backend.features.community.repository;

import com.medicare.backend.features.community.entity.UserGroupMembership;
import com.medicare.backend.features.community.enums.GroupRole;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.Collection;
import java.util.List;
import java.util.Set;

@Repository
public interface UserGroupMembershipRepository extends JpaRepository<UserGroupMembership, Long> {

    interface GroupMemberCountProjection {
        Long getGroupId();
        Long getMemberCount();
    }

    Optional<UserGroupMembership> findByGroupIdAndUserId(Long groupId, Long userId);

    List<UserGroupMembership> findAllByUserIdOrderByJoinedAtDesc(Long userId);

    @EntityGraph(attributePaths = {"group", "group.leadDoctor"})
    @Query(
            value = """
                    select membership from UserGroupMembership membership
                    where membership.user.id = :userId
                      and (:keyword is null
                           or lower(cast(membership.group.name as string)) like lower(concat('%', cast(:keyword as string), '%'))
                           or lower(cast(membership.group.description as string)) like lower(concat('%', cast(:keyword as string), '%'))
                           or lower(cast(membership.group.tags as string)) like lower(concat('%', cast(:keyword as string), '%')))
                    order by membership.joinedAt desc, membership.id desc
                    """,
            countQuery = """
                    select count(membership) from UserGroupMembership membership
                    where membership.user.id = :userId
                      and (:keyword is null
                           or lower(cast(membership.group.name as string)) like lower(concat('%', cast(:keyword as string), '%'))
                           or lower(cast(membership.group.description as string)) like lower(concat('%', cast(:keyword as string), '%'))
                           or lower(cast(membership.group.tags as string)) like lower(concat('%', cast(:keyword as string), '%')))
                    """
    )
    Page<UserGroupMembership> searchByUserId(
            @Param("userId") Long userId,
            @Param("keyword") String keyword,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"group.leadDoctor"})
    @Query("select membership from UserGroupMembership membership join fetch membership.group where membership.user.id = :userId order by membership.joinedAt desc")
    List<UserGroupMembership> findAllByUserIdWithGroupOrderByJoinedAtDesc(@Param("userId") Long userId);

    @Query("select membership from UserGroupMembership membership join fetch membership.user where membership.group.id = :groupId order by membership.groupRole desc, membership.joinedAt asc")
    List<UserGroupMembership> findAllByGroupIdWithUserOrderByGroupRoleDescJoinedAtAsc(@Param("groupId") Long groupId);

    @EntityGraph(attributePaths = {"user"})
    @Query(
            value = """
                    select membership from UserGroupMembership membership
                    join fetch membership.user
                    where membership.group.id = :groupId
                      and (:keyword is null
                           or lower(cast(membership.user.fullName as string)) like lower(concat('%', cast(:keyword as string), '%')))
                    order by case
                        when membership.groupRole = com.medicare.backend.features.community.enums.GroupRole.HOST then 0
                        when membership.groupRole = com.medicare.backend.features.community.enums.GroupRole.MODERATOR then 1
                        else 2
                    end asc, membership.joinedAt asc, membership.id asc
                    """,
            countQuery = """
                    select count(membership) from UserGroupMembership membership
                    where membership.group.id = :groupId
                      and (:keyword is null
                           or lower(cast(membership.user.fullName as string)) like lower(concat('%', cast(:keyword as string), '%')))
                    """
    )
    Page<UserGroupMembership> searchMembersByGroupId(
            @Param("groupId") Long groupId,
            @Param("keyword") String keyword,
            Pageable pageable
    );

    List<UserGroupMembership> findAllByGroupIdOrderByGroupRoleDescJoinedAtAsc(Long groupId);

    @Query("select membership.group.id from UserGroupMembership membership where membership.user.id = :userId and membership.group.id in :groupIds")
    Set<Long> findGroupIdsByUserIdAndGroupIdIn(
            @Param("userId") Long userId,
            @Param("groupIds") Collection<Long> groupIds
    );
    boolean existsByGroupIdAndUserId(Long groupId, Long userId);

    @Query("select membership.group.id as groupId, count(membership.id) as memberCount from UserGroupMembership membership where membership.group.id in :groupIds group by membership.group.id")
    List<GroupMemberCountProjection> countByGroupIdIn(@Param("groupIds") Collection<Long> groupIds);

    @EntityGraph(attributePaths = {"user"})
    List<UserGroupMembership> findTop100ByGroupIdOrderByGroupRoleDescJoinedAtAscIdAsc(Long groupId);

    boolean existsByGroupIdAndUserIdAndGroupRole(Long groupId, Long userId, GroupRole groupRole);

    long countByGroupId(Long groupId);

    long countByGroupIdAndGroupRole(Long groupId, GroupRole groupRole);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM UserGroupMembership membership WHERE membership.user.id = :userId")
    int deleteAllByUserId(@Param("userId") Long userId);

    @Modifying
    @Query("DELETE FROM UserGroupMembership membership WHERE membership.group.id = :groupId")
    void deleteAllByGroupId(@Param("groupId") Long groupId);
}

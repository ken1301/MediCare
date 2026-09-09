package com.medicare.backend.features.community.repository;

import com.medicare.backend.features.community.entity.ChatGroup;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ChatGroupRepository extends JpaRepository<ChatGroup, Long> {
    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT g FROM ChatGroup g WHERE g.id = :groupId")
    Optional<ChatGroup> findByIdForUpdate(@Param("groupId") Long groupId);

    List<ChatGroup> findAllByOrderByNameAsc();

    boolean existsByNameIgnoreCase(String name);

    boolean existsByCategoryIgnoreCaseAndIsPrivateFalse(String category);

    Optional<ChatGroup> findFirstByCategoryIgnoreCaseAndIsPrivateFalse(String category);

    Optional<ChatGroup> findByLeadDoctorIdAndIsPrivateTrue(Long leadDoctorId);

    @EntityGraph(attributePaths = {"leadDoctor"})
    @Query("SELECT g FROM ChatGroup g WHERE g.isPrivate = true AND g.leadDoctor.id IN :leadDoctorIds")
    List<ChatGroup> findByLeadDoctorIdInAndIsPrivateTrue(@Param("leadDoctorIds") Collection<Long> leadDoctorIds);

    @EntityGraph(attributePaths = {"leadDoctor"})
    @Query("SELECT g FROM ChatGroup g WHERE g.isPrivate = false AND LOWER(g.category) IN :categories ORDER BY g.id ASC")
    List<ChatGroup> findByIsPrivateFalseAndCategoryInIgnoreCase(@Param("categories") Collection<String> categories);

    @EntityGraph(attributePaths = {"leadDoctor"})
    @Query("""
            SELECT g FROM ChatGroup g
            WHERE (:keyword IS NULL
                OR LOWER(CAST(g.name AS string)) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))
                OR LOWER(CAST(g.description AS string)) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))
                OR LOWER(CAST(g.tags AS string)) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')))
              AND (:category IS NULL OR LOWER(CAST(g.category AS string)) = LOWER(CAST(:category AS string)))
            ORDER BY g.name ASC
            """)
    List<ChatGroup> searchGroups(@Param("keyword") String keyword, @Param("category") String category);

    @EntityGraph(attributePaths = {"leadDoctor"})
    @Query(
            value = """
                    SELECT g FROM ChatGroup g
                    WHERE (:keyword IS NULL
                        OR LOWER(CAST(g.name AS string)) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))
                        OR LOWER(CAST(g.description AS string)) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))
                        OR LOWER(CAST(g.tags AS string)) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')))
                      AND (:category IS NULL OR LOWER(CAST(g.category AS string)) = LOWER(CAST(:category AS string)))
                      AND (g.isPrivate = false
                           OR :admin = true
                           OR EXISTS (
                               SELECT membership.id FROM UserGroupMembership membership
                               WHERE membership.group.id = g.id
                                 AND membership.user.id = :userId
                           ))
                    ORDER BY g.name ASC, g.id ASC
                    """,
            countQuery = """
                    SELECT COUNT(g) FROM ChatGroup g
                    WHERE (:keyword IS NULL
                        OR LOWER(CAST(g.name AS string)) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))
                        OR LOWER(CAST(g.description AS string)) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))
                        OR LOWER(CAST(g.tags AS string)) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')))
                      AND (:category IS NULL OR LOWER(CAST(g.category AS string)) = LOWER(CAST(:category AS string)))
                      AND (g.isPrivate = false
                           OR :admin = true
                           OR EXISTS (
                               SELECT membership.id FROM UserGroupMembership membership
                               WHERE membership.group.id = g.id
                                 AND membership.user.id = :userId
                           ))
                    """
    )
    Page<ChatGroup> searchVisibleGroups(
            @Param("keyword") String keyword,
            @Param("category") String category,
            @Param("userId") Long userId,
            @Param("admin") boolean admin,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"leadDoctor"})
    @Query(
            value = """
                    SELECT g FROM ChatGroup g
                    WHERE g.isPrivate = false
                      AND (:keyword IS NULL
                        OR LOWER(CAST(g.name AS string)) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))
                        OR LOWER(CAST(g.description AS string)) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))
                        OR LOWER(CAST(g.tags AS string)) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')))
                      AND NOT EXISTS (
                          SELECT membership.id FROM UserGroupMembership membership
                          WHERE membership.group.id = g.id
                            AND membership.user.id = :userId
                      )
                    ORDER BY g.name ASC, g.id ASC
                    """,
            countQuery = """
                    SELECT COUNT(g) FROM ChatGroup g
                    WHERE g.isPrivate = false
                      AND (:keyword IS NULL
                        OR LOWER(CAST(g.name AS string)) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))
                        OR LOWER(CAST(g.description AS string)) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))
                        OR LOWER(CAST(g.tags AS string)) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')))
                      AND NOT EXISTS (
                          SELECT membership.id FROM UserGroupMembership membership
                          WHERE membership.group.id = g.id
                            AND membership.user.id = :userId
                      )
                    """
    )
    Page<ChatGroup> searchDiscoverableGroups(
            @Param("keyword") String keyword,
            @Param("userId") Long userId,
            Pageable pageable
    );
}

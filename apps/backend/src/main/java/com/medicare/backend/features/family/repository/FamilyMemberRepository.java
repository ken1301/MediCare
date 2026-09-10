package com.medicare.backend.features.family.repository;

import com.medicare.backend.features.family.entity.FamilyMember;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Collection;
import java.util.Optional;

@Repository
public interface FamilyMemberRepository extends JpaRepository<FamilyMember, Long> {
    List<FamilyMember> findAllByFamilyId(Long familyId);
    @Query("SELECT fm FROM FamilyMember fm JOIN FETCH fm.user WHERE fm.family.id = :familyId ORDER BY fm.joinedAt ASC, fm.id ASC")
    List<FamilyMember> findAllByFamilyIdWithUser(@Param("familyId") Long familyId);
    @Query("SELECT fm.family.id AS familyId, COUNT(fm.id) AS count FROM FamilyMember fm WHERE fm.family.id IN :familyIds GROUP BY fm.family.id")
    List<FamilyMemberCountProjection> countByFamilyIdIn(@Param("familyIds") Collection<Long> familyIds);
    Optional<FamilyMember> findByFamilyIdAndUserId(Long familyId, Long userId);
    List<FamilyMember> findAllByUserId(Long userId);
    boolean existsByFamilyIdAndUserId(Long familyId, Long userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM FamilyMember member WHERE member.user.id = :userId")
    int deleteAllByUserId(@Param("userId") Long userId);

    /**
     * Used by FamilyContextInterceptor to verify BOLA/IDOR protection.
     * Joins to users table to look up by email (the principal name in SecurityContext).
     */
    @Query("SELECT fm FROM FamilyMember fm " +
           "JOIN fm.user u " +
           "WHERE fm.family.id = :familyId AND u.email = :email")
    Optional<FamilyMember> findByFamilyIdAndUserEmail(@Param("familyId") Long familyId,
                                                      @Param("email") String email);

    /**
     * Fetches all memberships for a user with their families eagerly loaded.
     * Used by getMyFamilies() to build FamilySummaryResponse list efficiently.
     */
    @Query("SELECT fm FROM FamilyMember fm " +
           "JOIN FETCH fm.family f " +
           "JOIN FETCH f.owner " +
           "WHERE fm.user.id = :userId " +
           "ORDER BY fm.joinedAt ASC")
    List<FamilyMember> findAllByUserIdWithFamily(@Param("userId") Long userId);

    @Query(value = """
            SELECT fm FROM FamilyMember fm
            JOIN FETCH fm.family f
            JOIN FETCH f.owner
            WHERE fm.user.id = :userId
            ORDER BY fm.joinedAt ASC, fm.id ASC
            """,
            countQuery = """
            SELECT COUNT(fm) FROM FamilyMember fm
            WHERE fm.user.id = :userId
            """)
    Page<FamilyMember> findPageByUserIdWithFamily(
            @Param("userId") Long userId,
            Pageable pageable
    );
}

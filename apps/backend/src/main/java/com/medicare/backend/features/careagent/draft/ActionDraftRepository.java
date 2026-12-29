package com.medicare.backend.features.careagent.draft;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ActionDraftRepository extends JpaRepository<ActionDraft, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select draft from ActionDraft draft where draft.id = :id")
    Optional<ActionDraft> findByIdForUpdate(@Param("id") Long id);

    /** Locked so the job never overwrites a draft that is being confirmed. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select draft from ActionDraft draft
            where draft.status = :status and draft.expiresAt <= :now
            order by draft.expiresAt, draft.id
            """)
    List<ActionDraft> findOverdueForUpdate(
            @Param("status") ActionDraftStatus status, @Param("now") Instant now, Limit limit);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select draft from ActionDraft draft
            where draft.contentPurgedAt is null and draft.expiresAt <= :before
            order by draft.expiresAt, draft.id
            """)
    List<ActionDraft> findUnpurgedForUpdate(@Param("before") Instant before, Limit limit);
}

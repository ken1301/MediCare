package com.medicare.backend.features.careagent.agent.run;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AgentRunRepository extends JpaRepository<AgentRun, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select run from AgentRun run where run.id = :id")
    Optional<AgentRun> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select run from AgentRun run where run.userId = :userId and run.requestKeyHash = :keyHash")
    Optional<AgentRun> findByKeyForUpdate(@Param("userId") Long userId, @Param("keyHash") String keyHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select run from AgentRun run where run.session.id = :sessionId and run.status = :status")
    List<AgentRun> findBySessionAndStatusForUpdate(
            @Param("sessionId") Long sessionId, @Param("status") AgentRunStatus status);

    Optional<AgentRun> findFirstBySessionIdOrderByIdDesc(Long sessionId);

    List<AgentRun> findBySessionId(Long sessionId);
}

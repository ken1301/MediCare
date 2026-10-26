package com.medicare.backend.features.booking.repository;

import com.medicare.backend.features.booking.entity.ConsultationMessage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ConsultationMessageRepository extends JpaRepository<ConsultationMessage, Long> {
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "sender")
    List<ConsultationMessage> findAllByThreadIdOrderByCreatedAtAscIdAsc(Long threadId);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "sender")
    @Query(
        value = "SELECT message FROM ConsultationMessage message " +
                "WHERE message.thread.id = :threadId " +
                "ORDER BY message.createdAt ASC, message.id ASC",
        countQuery = "SELECT COUNT(message) FROM ConsultationMessage message " +
                "WHERE message.thread.id = :threadId"
    )
    Page<ConsultationMessage> findPageByThreadIdOrderByCreatedAtAscIdAsc(
            @Param("threadId") Long threadId, Pageable pageable);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "sender")
    @Query(
        value = "SELECT message FROM ConsultationMessage message " +
                "WHERE message.thread.id = :threadId " +
                "ORDER BY message.createdAt DESC, message.id DESC",
        countQuery = "SELECT COUNT(message) FROM ConsultationMessage message " +
                "WHERE message.thread.id = :threadId"
    )
    Page<ConsultationMessage> findLatestPageByThreadId(
            @Param("threadId") Long threadId, Pageable pageable);
}

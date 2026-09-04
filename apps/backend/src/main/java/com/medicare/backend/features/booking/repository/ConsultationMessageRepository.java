package com.medicare.backend.features.booking.repository;

import com.medicare.backend.features.booking.entity.ConsultationMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ConsultationMessageRepository extends JpaRepository<ConsultationMessage, Long> {
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "sender")
    List<ConsultationMessage> findAllByThreadIdOrderByCreatedAtAscIdAsc(Long threadId);
}

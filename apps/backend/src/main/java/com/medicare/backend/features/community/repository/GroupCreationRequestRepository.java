package com.medicare.backend.features.community.repository;

import com.medicare.backend.features.community.entity.GroupCreationRequest;
import com.medicare.backend.features.community.enums.GroupCreationRequestStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface GroupCreationRequestRepository extends JpaRepository<GroupCreationRequest, Long> {

    boolean existsByRequesterIdAndStatus(Long requesterId, GroupCreationRequestStatus status);

    boolean existsByNameIgnoreCaseAndStatus(String name, GroupCreationRequestStatus status);

    @EntityGraph(attributePaths = {"requester", "reviewer"})
    List<GroupCreationRequest> findAllByOrderByCreatedAtDesc();

    @EntityGraph(attributePaths = {"requester", "reviewer"})
    List<GroupCreationRequest> findTop100ByOrderByCreatedAtDescIdDesc();

    @EntityGraph(attributePaths = {"requester", "reviewer"})
    List<GroupCreationRequest> findAllByRequesterIdOrderByCreatedAtDesc(Long requesterId);

    @EntityGraph(attributePaths = {"requester", "reviewer"})
    List<GroupCreationRequest> findTop100ByRequesterIdOrderByCreatedAtDescIdDesc(Long requesterId);

    @EntityGraph(attributePaths = {"requester", "reviewer"})
    @Query(
            value = "select request from GroupCreationRequest request order by request.createdAt desc, request.id desc",
            countQuery = "select count(request) from GroupCreationRequest request"
    )
    Page<GroupCreationRequest> findPageOrderByCreatedAtDesc(Pageable pageable);

    @EntityGraph(attributePaths = {"requester", "reviewer"})
    Page<GroupCreationRequest> findByStatusOrderByCreatedAtDescIdDesc(
            GroupCreationRequestStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"requester", "reviewer"})
    @Query(
            value = "select request from GroupCreationRequest request where request.requester.id = :requesterId order by request.createdAt desc, request.id desc",
            countQuery = "select count(request) from GroupCreationRequest request where request.requester.id = :requesterId"
    )
    Page<GroupCreationRequest> findPageByRequesterIdOrderByCreatedAtDesc(
            @Param("requesterId") Long requesterId,
            Pageable pageable
    );
}

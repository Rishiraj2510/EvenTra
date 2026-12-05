package com.eventra.agent;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface AgentApprovalRepository extends JpaRepository<AgentApproval, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AgentApproval> findWithLockById(UUID id);

    boolean existsByEventIdAndActionAndStatus(UUID eventId, String action, String status);

    boolean existsByEventIdAndActionAndStatusAndTargetVolunteerId(UUID eventId, String action, String status, UUID targetVolunteerId);

    List<AgentApproval> findTop50ByEventIdOrderByCreatedAtDescIdDesc(UUID eventId);
}

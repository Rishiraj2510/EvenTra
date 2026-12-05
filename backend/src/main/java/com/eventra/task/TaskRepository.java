package com.eventra.task;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface TaskRepository extends JpaRepository<Task, UUID> {
    List<Task> findByEventId(UUID eventId);
    long countByEventId(UUID eventId);
    long countByEventIdAndStatusNot(UUID eventId, String status);
    List<Task> findByEventIdOrderByTaskDateAscStartTimeAscIdAsc(UUID eventId);
}


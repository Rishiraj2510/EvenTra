package com.eventra.agent;

import com.eventra.agent.dto.ApprovalResponse;
import com.eventra.audit.AgentAudit;
import com.eventra.audit.AgentAuditRepository;
import com.eventra.event.EventConflictException;
import com.eventra.event.EventNotFoundException;
import com.eventra.event.EventRepository;
import com.eventra.plan.PlanService;
import com.eventra.volunteer.Volunteer;
import com.eventra.volunteer.VolunteerNotFoundException;
import com.eventra.volunteer.VolunteerRepository;
import com.eventra.volunteer.VolunteerService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Service
class ApprovalTxService {

    private static final Logger log = LoggerFactory.getLogger(ApprovalTxService.class);

    static final String ACTION_GENERATE_PLAN = "generate_plan";
    static final String ACTION_REMOVE_VOLUNTEER = "remove_volunteer";
    static final String STATUS_PENDING = "pending";
    static final String STATUS_APPROVED = "approved";
    static final String STATUS_REJECTED = "rejected";
    static final String STATUS_EXECUTED = "executed";
    static final String STATUS_FAILED = "failed";

    static final String AUDIT_PROPOSED = "proposed";
    static final String AUDIT_APPROVED = "approved";
    static final String AUDIT_REJECTED = "rejected";
    static final String AUDIT_EXECUTED = "executed";
    static final String AUDIT_FAILED = "failed";

    private static Instant lastTimestamp = Instant.EPOCH;

    private final EventRepository eventRepository;
    private final AgentApprovalRepository approvalRepository;
    private final AgentAuditRepository auditRepository;
    private final PlanService planService;
    private final VolunteerRepository volunteerRepository;
    private final VolunteerService volunteerService;

    ApprovalTxService(
            EventRepository eventRepository,
            AgentApprovalRepository approvalRepository,
            AgentAuditRepository auditRepository,
            PlanService planService,
            VolunteerRepository volunteerRepository,
            VolunteerService volunteerService
    ) {
        this.eventRepository = eventRepository;
        this.approvalRepository = approvalRepository;
        this.auditRepository = auditRepository;
        this.planService = planService;
        this.volunteerRepository = volunteerRepository;
        this.volunteerService = volunteerService;
    }

    static synchronized Instant nextTimestamp() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        if (!now.isAfter(lastTimestamp)) {
            now = lastTimestamp.plus(1, ChronoUnit.MICROS);
        }
        lastTimestamp = now;
        return now;
    }

    @Transactional
    public boolean propose(UUID eventId, UUID userId) {
        eventRepository.findWithLockById(eventId)
                .orElseThrow(() -> new EventNotFoundException("Event not found"));

        if (approvalRepository.existsByEventIdAndActionAndStatus(eventId, ACTION_GENERATE_PLAN, STATUS_PENDING)) {
            log.info("Pending approval already exists: eventId={}", eventId);
            return false;
        }

        AgentApproval approval = new AgentApproval(
                eventId,
                userId,
                ACTION_GENERATE_PLAN,
                STATUS_PENDING,
                nextTimestamp()
        );
        approval = approvalRepository.saveAndFlush(approval);

        auditRepository.save(new AgentAudit(
                approval.getId(),
                eventId,
                userId,
                AUDIT_PROPOSED,
                nextTimestamp()
        ));

        log.info("Proposed approval: approvalId={} eventId={} actorId={}", approval.getId(), eventId, userId);
        return true;
    }

    @Transactional
    public boolean proposeRemoval(UUID eventId, UUID userId, UUID targetVolunteerId) {
        eventRepository.findWithLockById(eventId)
                .orElseThrow(() -> new EventNotFoundException("Event not found"));

        if (approvalRepository.existsByEventIdAndActionAndStatusAndTargetVolunteerId(
                eventId, ACTION_REMOVE_VOLUNTEER, STATUS_PENDING, targetVolunteerId)) {
            log.info("Pending removal approval already exists: eventId={} targetVolunteerId={}", eventId, targetVolunteerId);
            return false;
        }

        AgentApproval approval = new AgentApproval(
                eventId,
                userId,
                ACTION_REMOVE_VOLUNTEER,
                STATUS_PENDING,
                nextTimestamp(),
                targetVolunteerId
        );
        approval = approvalRepository.saveAndFlush(approval);

        auditRepository.save(new AgentAudit(
                approval.getId(),
                eventId,
                userId,
                AUDIT_PROPOSED,
                nextTimestamp()
        ));

        log.info("Proposed removal approval: approvalId={} eventId={} actorId={} targetVolunteerId={}",
                approval.getId(), eventId, userId, targetVolunteerId);
        return true;
    }

    @Transactional
    public ApprovalResponse executeDecision(UUID approvalId, UUID userId, boolean approve) {
        AgentApproval approval = approvalRepository.findWithLockById(approvalId)
                .orElseThrow(() -> new EventNotFoundException("Approval not found"));

        if (!STATUS_PENDING.equals(approval.getStatus())) {
            throw new EventConflictException("Approval already decided");
        }

        if (!approve) {
            approval.setStatus(STATUS_REJECTED);
            approval.setDecidedBy(userId);
            approval.setDecidedAt(nextTimestamp());
            approval = approvalRepository.save(approval);

            auditRepository.save(new AgentAudit(
                    approval.getId(),
                    approval.getEventId(),
                    userId,
                    AUDIT_REJECTED,
                    nextTimestamp()
            ));

            log.info("Rejected approval: approvalId={} eventId={} actorId={}",
                    approval.getId(), approval.getEventId(), userId);
            return ApprovalResponse.from(approval);
        }

        approval.setStatus(STATUS_APPROVED);
        approval.setDecidedBy(userId);
        approval.setDecidedAt(nextTimestamp());
        approval = approvalRepository.save(approval);

        auditRepository.save(new AgentAudit(
                approval.getId(),
                approval.getEventId(),
                userId,
                AUDIT_APPROVED,
                nextTimestamp()
        ));

        try {
            if (ACTION_GENERATE_PLAN.equals(approval.getAction())) {
                planService.generate(approval.getEventId());
            } else if (ACTION_REMOVE_VOLUNTEER.equals(approval.getAction())) {
                UUID targetId = approval.getTargetVolunteerId();
                if (targetId == null) {
                    throw new VolunteerNotFoundException("Volunteer not found");
                }
                Volunteer target = volunteerRepository.findById(targetId).orElse(null);
                if (target != null && !approval.getEventId().equals(target.getEventId())) {
                    throw new VolunteerNotFoundException("Volunteer not found");
                }
                volunteerService.delete(targetId);
            }
        } catch (RuntimeException ex) {
            throw new GenerateFailedException(ex);
        }

        approval.setStatus(STATUS_EXECUTED);
        approval.setExecutedAt(nextTimestamp());
        approval = approvalRepository.save(approval);

        auditRepository.save(new AgentAudit(
                approval.getId(),
                approval.getEventId(),
                userId,
                AUDIT_EXECUTED,
                nextTimestamp()
        ));

        log.info("Executed approval: approvalId={} eventId={} actorId={}",
                approval.getId(), approval.getEventId(), userId);
        return ApprovalResponse.from(approval);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(UUID approvalId, UUID userId) {
        AgentApproval approval = approvalRepository.findWithLockById(approvalId)
                .orElseThrow(() -> new EventNotFoundException("Approval not found"));

        if (STATUS_PENDING.equals(approval.getStatus())) {
            approval.setStatus(STATUS_FAILED);
            approval.setDecidedBy(userId);
            approval.setDecidedAt(nextTimestamp());
            approvalRepository.save(approval);

            auditRepository.save(new AgentAudit(
                    approval.getId(),
                    approval.getEventId(),
                    userId,
                    AUDIT_FAILED,
                    nextTimestamp()
            ));

            log.info("Recorded approval failure: approvalId={} eventId={} actorId={}",
                    approval.getId(), approval.getEventId(), userId);
        }
    }

    static final class GenerateFailedException extends RuntimeException {
        private final RuntimeException original;

        GenerateFailedException(RuntimeException original) {
            this.original = original;
        }

        RuntimeException getOriginal() {
            return original;
        }
    }
}

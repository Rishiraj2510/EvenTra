package com.eventra.agent;

import com.eventra.agent.dto.ApprovalResponse;
import com.eventra.agent.dto.AuditResponse;
import com.eventra.audit.AgentAuditRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class ApprovalService {

    private static final Logger log = LoggerFactory.getLogger(ApprovalService.class);

    private final ApprovalTxService approvalTxService;
    private final AgentApprovalRepository approvalRepository;
    private final AgentAuditRepository auditRepository;

    public ApprovalService(
            ApprovalTxService approvalTxService,
            AgentApprovalRepository approvalRepository,
            AgentAuditRepository auditRepository
    ) {
        this.approvalTxService = approvalTxService;
        this.approvalRepository = approvalRepository;
        this.auditRepository = auditRepository;
    }

    public boolean propose(UUID eventId, UUID userId) {
        try {
            return approvalTxService.propose(eventId, userId);
        } catch (DataIntegrityViolationException ex) {
            log.info("Pending approval index prevented duplicate: eventId={}", eventId);
            return false;
        }
    }

    public boolean proposeRemoval(UUID eventId, UUID userId, UUID targetVolunteerId) {
        try {
            return approvalTxService.proposeRemoval(eventId, userId, targetVolunteerId);
        } catch (DataIntegrityViolationException ex) {
            log.info("Pending removal approval index prevented duplicate: eventId={} targetVolunteerId={}",
                    eventId, targetVolunteerId);
            return false;
        }
    }

    public ApprovalResponse decide(UUID approvalId, UUID userId, boolean approve) {
        try {
            return approvalTxService.executeDecision(approvalId, userId, approve);
        } catch (ApprovalTxService.GenerateFailedException ex) {
            approvalTxService.recordFailure(approvalId, userId);
            throw ex.getOriginal();
        }
    }

    @Transactional(readOnly = true)
    public List<ApprovalResponse> listApprovals(UUID eventId) {
        List<ApprovalResponse> list = approvalRepository.findTop50ByEventIdOrderByCreatedAtDescIdDesc(eventId)
                .stream()
                .map(ApprovalResponse::from)
                .toList();
        log.info("Listed approvals: eventId={} count={}", eventId, list.size());
        return list;
    }

    @Transactional(readOnly = true)
    public List<AuditResponse> listAudit(UUID eventId) {
        List<AuditResponse> list = auditRepository.findTop100ByEventIdOrderByCreatedAtDescIdDesc(eventId)
                .stream()
                .map(AuditResponse::from)
                .toList();
        log.info("Listed audit entries: eventId={} count={}", eventId, list.size());
        return list;
    }
}

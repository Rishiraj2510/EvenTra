package com.eventra.agent;

import com.eventra.agent.dto.ApprovalResponse;
import com.eventra.agent.dto.AuditResponse;
import com.eventra.auth.UserPrincipal;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/agent")
public class AgentApprovalController {

    private final ApprovalService approvalService;

    public AgentApprovalController(ApprovalService approvalService) {
        this.approvalService = approvalService;
    }

    @GetMapping("/approvals")
    @PreAuthorize("hasRole('ORGANISER')")
    public ResponseEntity<List<ApprovalResponse>> listApprovals(@RequestParam UUID eventId) {
        return ResponseEntity.ok(approvalService.listApprovals(eventId));
    }

    @PostMapping("/approvals/{id}/approve")
    @PreAuthorize("hasRole('ORGANISER')")
    public ResponseEntity<ApprovalResponse> approve(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(approvalService.decide(id, principal.getId(), true));
    }

    @PostMapping("/approvals/{id}/reject")
    @PreAuthorize("hasRole('ORGANISER')")
    public ResponseEntity<ApprovalResponse> reject(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(approvalService.decide(id, principal.getId(), false));
    }

    @GetMapping("/audit")
    @PreAuthorize("hasRole('ORGANISER')")
    public ResponseEntity<List<AuditResponse>> listAudit(@RequestParam UUID eventId) {
        return ResponseEntity.ok(approvalService.listAudit(eventId));
    }
}

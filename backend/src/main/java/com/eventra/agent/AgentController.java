package com.eventra.agent;

import com.eventra.agent.dto.ChatRequest;
import com.eventra.agent.dto.ChatResponse;
import com.eventra.auth.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/agent")
public class AgentController {

    private final AgentService agentService;

    public AgentController(AgentService agentService) {
        this.agentService = agentService;
    }

    @PostMapping("/chat")
    @PreAuthorize("hasRole('ORGANISER')")
    public ResponseEntity<ChatResponse> chat(
            @Valid @RequestBody ChatRequest req,
            @AuthenticationPrincipal UserPrincipal principal) {
        ChatResponse resp = agentService.chat(req.eventId(), req.messages(), principal.getId());
        return ResponseEntity.ok(resp);
    }
}

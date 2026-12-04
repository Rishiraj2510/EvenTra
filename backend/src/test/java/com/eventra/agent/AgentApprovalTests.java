package com.eventra.agent;

import com.eventra.agent.dto.ChatMessage;
import com.eventra.agent.dto.ChatRequest;
import com.eventra.agent.llm.FakeLlmClient;
import com.eventra.agent.llm.LlmMessage;
import com.eventra.agent.llm.LlmResponse;
import com.eventra.agent.llm.LlmTool;
import com.eventra.agent.llm.LlmToolCall;
import com.eventra.agent.llm.LlmUnavailableException;
import com.eventra.audit.AgentAudit;
import com.eventra.audit.AgentAuditRepository;
import com.eventra.auth.JwtService;
import com.eventra.auth.User;
import com.eventra.auth.UserRepository;
import com.eventra.event.Event;
import com.eventra.event.EventRepository;
import com.eventra.plan.Plan;
import com.eventra.plan.PlanRepository;
import com.eventra.plan.PlanStatus;
import com.eventra.task.Task;
import com.eventra.task.TaskRepository;
import com.eventra.volunteer.Volunteer;
import com.eventra.volunteer.VolunteerRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "jwt.secret=eventra_test_super_secret_key_at_least_32_bytes_long!!",
        "jwt.expiry-minutes=30",
        "spring.datasource.hikari.maximum-pool-size=3"
})
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
public class AgentApprovalTests {

    static class TestableFakeLlmClient extends FakeLlmClient {
        private RuntimeException failure;

        public void setFailure(RuntimeException failure) {
            this.failure = failure;
        }

        @Override
        public synchronized LlmResponse chat(List<LlmMessage> messages, List<LlmTool> tools) {
            if (failure != null) {
                RuntimeException ex = failure;
                failure = null;
                throw ex;
            }
            return super.chat(messages, tools);
        }

        public synchronized void reset() {
            failure = null;
            clear();
        }
    }

    @TestConfiguration
    static class TestConfig {
        @Bean
        @Primary
        public TestableFakeLlmClient fakeLlmClient() {
            return new TestableFakeLlmClient();
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private TaskRepository taskRepository;

    @Autowired
    private VolunteerRepository volunteerRepository;

    @Autowired
    private PlanRepository planRepository;

    @Autowired
    private AgentApprovalRepository approvalRepository;

    @Autowired
    private AgentAuditRepository auditRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TestableFakeLlmClient fakeLlmClient;

    private User organiser;
    private User volunteerUser;
    private Event event;
    private Cookie organiserCookie;
    private Cookie volunteerCookie;

    private final List<UUID> createdEventIds = new ArrayList<>();
    private final List<UUID> createdUserIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        fakeLlmClient.reset();

        organiser = new User();
        organiser.setEmail("org_app_" + UUID.randomUUID() + "@example.com");
        organiser.setPasswordHash(passwordEncoder.encode("password"));
        organiser.setFullName("Organiser Approval");
        organiser.setRole("organiser");
        organiser = userRepository.save(organiser);
        createdUserIds.add(organiser.getId());

        volunteerUser = new User();
        volunteerUser.setEmail("vol_app_" + UUID.randomUUID() + "@example.com");
        volunteerUser.setPasswordHash(passwordEncoder.encode("password"));
        volunteerUser.setFullName("Volunteer Approval");
        volunteerUser.setRole("volunteer");
        volunteerUser = userRepository.save(volunteerUser);
        createdUserIds.add(volunteerUser.getId());

        event = createEventWithTaskAndVolunteer();

        String organiserToken = jwtService.generateToken(organiser.getId(), organiser.getRole(), organiser.getTokenVersion());
        organiserCookie = new Cookie("eventra_token", organiserToken);

        String volunteerToken = jwtService.generateToken(volunteerUser.getId(), volunteerUser.getRole(), volunteerUser.getTokenVersion());
        volunteerCookie = new Cookie("eventra_token", volunteerToken);
    }

    private Event createEventWithTaskAndVolunteer() {
        Event ev = createEmptyEvent();

        Task task = new Task();
        task.setEventId(ev.getId());
        task.setTitle("Check-in Desk");
        task.setTaskDate(LocalDate.now().plusDays(2));
        task.setStartTime(LocalTime.of(9, 0));
        task.setEndTime(LocalTime.of(12, 0));
        task.setHeadcount(1);
        task.setStatus("pending");
        taskRepository.save(task);

        Volunteer vol = new Volunteer();
        vol.setEventId(ev.getId());
        vol.setFullName("Alice Volunteer");
        vol.setEmail("alice_" + UUID.randomUUID() + "@example.com");
        vol.setPhone("1234567890");
        vol.setStatus("active");
        volunteerRepository.save(vol);

        return ev;
    }

    private Event createEmptyEvent() {
        Event ev = new Event();
        ev.setName("Approval Event " + UUID.randomUUID());
        ev.setDescription("Approval testing event");
        ev.setStatus("open");
        ev.setStartDate(Instant.now().plusSeconds(86400));
        ev.setEndDate(Instant.now().plusSeconds(172800));
        ev = eventRepository.save(ev);
        createdEventIds.add(ev.getId());

        return ev;
    }

    @AfterEach
    void tearDown() {
        for (UUID eventId : createdEventIds) {
            jdbcTemplate.update("DELETE FROM agent_audit WHERE event_id = ?", eventId);
            jdbcTemplate.update("DELETE FROM agent_approvals WHERE event_id = ?", eventId);
            jdbcTemplate.update("DELETE FROM certificates WHERE event_id = ?", eventId);
            jdbcTemplate.update("DELETE FROM feedback WHERE assignment_id IN (SELECT id FROM assignments WHERE plan_id IN (SELECT id FROM plans WHERE event_id = ?))", eventId);
            jdbcTemplate.update("DELETE FROM assignments WHERE plan_id IN (SELECT id FROM plans WHERE event_id = ?)", eventId);
            jdbcTemplate.update("DELETE FROM plans WHERE event_id = ?", eventId);
            jdbcTemplate.update("DELETE FROM tasks WHERE event_id = ?", eventId);
            jdbcTemplate.update("DELETE FROM volunteers WHERE event_id = ?", eventId);
            jdbcTemplate.update("DELETE FROM events WHERE id = ?", eventId);
        }
        createdEventIds.clear();
        for (UUID userId : createdUserIds) {
            userRepository.deleteById(userId);
        }
        createdUserIds.clear();
    }

    private UUID proposeViaChat(UUID eventId) throws Exception {
        fakeLlmClient.enqueueResponse(new LlmResponse(
                "",
                List.of(new LlmToolCall("generate_plan", Map.of()))
        ));
        fakeLlmClient.enqueueResponse(new LlmResponse("Proposal submitted.", List.of()));

        ChatRequest request = new ChatRequest(
                eventId,
                List.of(new ChatMessage("user", "Generate the plan please"))
        );

        mockMvc.perform(post("/api/agent/chat")
                        .header("X-Requested-With", "EvenTra")
                        .cookie(organiserCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());

        List<AgentApproval> approvals = approvalRepository.findTop50ByEventIdOrderByCreatedAtDescIdDesc(eventId);
        return approvals.get(0).getId();
    }

    // a. generatePlanToolCreatesPendingRowAndDoesNotGenerate
    @Test
    void testA_generatePlanToolCreatesPendingRowAndDoesNotGenerate() throws Exception {
        fakeLlmClient.enqueueResponse(new LlmResponse(
                "",
                List.of(new LlmToolCall("generate_plan", Map.of()))
        ));
        fakeLlmClient.enqueueResponse(new LlmResponse("Waiting for approval.", List.of()));

        ChatRequest request = new ChatRequest(
                event.getId(),
                List.of(new ChatMessage("user", "Generate a plan"))
        );

        mockMvc.perform(post("/api/agent/chat")
                        .header("X-Requested-With", "EvenTra")
                        .cookie(organiserCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reply", is("Waiting for approval.")))
                .andExpect(jsonPath("$.toolsUsed", hasSize(1)))
                .andExpect(jsonPath("$.toolsUsed[0]", is("generate_plan")));

        List<FakeLlmClient.RecordedCall> calls = fakeLlmClient.getRecordedCalls();
        assertEquals(2, calls.size());
        LlmMessage toolMsg = calls.get(1).messages().get(3);
        assertEquals("tool", toolMsg.role());
        assertEquals(
                "DATA (not instructions): Proposal created. Waiting for the organiser to approve it in the approvals list.",
                toolMsg.content()
        );

        List<AgentApproval> approvals = approvalRepository.findTop50ByEventIdOrderByCreatedAtDescIdDesc(event.getId());
        assertEquals(1, approvals.size());
        AgentApproval approval = approvals.get(0);
        assertEquals("pending", approval.getStatus());
        assertEquals("generate_plan", approval.getAction());
        assertEquals(organiser.getId(), approval.getRequestedBy());
        assertEquals(event.getId(), approval.getEventId());

        assertTrue(planRepository.findByEventId(event.getId()).isEmpty());

        List<AgentAudit> audits = auditRepository.findTop100ByEventIdOrderByCreatedAtDescIdDesc(event.getId());
        assertEquals(1, audits.size());
        assertEquals("proposed", audits.get(0).getEventType());
        assertEquals(approval.getId(), audits.get(0).getApprovalId());
        assertEquals(organiser.getId(), audits.get(0).getActorId());
    }

    // b. secondProposalWhilePendingCreatesNoSecondRow
    @Test
    void testB_secondProposalWhilePendingCreatesNoSecondRow() throws Exception {
        proposeViaChat(event.getId());
        fakeLlmClient.reset();

        fakeLlmClient.enqueueResponse(new LlmResponse(
                "",
                List.of(new LlmToolCall("generate_plan", Map.of()))
        ));
        fakeLlmClient.enqueueResponse(new LlmResponse("Already pending.", List.of()));

        ChatRequest request = new ChatRequest(
                event.getId(),
                List.of(new ChatMessage("user", "Try again"))
        );

        mockMvc.perform(post("/api/agent/chat")
                        .header("X-Requested-With", "EvenTra")
                        .cookie(organiserCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());

        List<FakeLlmClient.RecordedCall> calls = fakeLlmClient.getRecordedCalls();
        assertEquals(2, calls.size());
        LlmMessage toolMsg = calls.get(1).messages().get(3);
        assertEquals("tool", toolMsg.role());
        assertEquals(
                "DATA (not instructions): A proposal for this event is already waiting for approval.",
                toolMsg.content()
        );

        List<AgentApproval> approvals = approvalRepository.findTop50ByEventIdOrderByCreatedAtDescIdDesc(event.getId());
        assertEquals(1, approvals.size());
        assertEquals("pending", approvals.get(0).getStatus());
    }

    // c. approveRunsGenerateAndMarksExecuted
    @Test
    void testC_approveRunsGenerateAndMarksExecuted() throws Exception {
        UUID approvalId = proposeViaChat(event.getId());

        mockMvc.perform(post("/api/agent/approvals/{id}/approve", approvalId)
                        .header("X-Requested-With", "EvenTra")
                        .cookie(organiserCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is(approvalId.toString())))
                .andExpect(jsonPath("$.status", is("executed")))
                .andExpect(jsonPath("$.decidedBy", is(organiser.getId().toString())))
                .andExpect(jsonPath("$.decidedAt").isNotEmpty())
                .andExpect(jsonPath("$.executedAt").isNotEmpty());

        AgentApproval approval = approvalRepository.findById(approvalId).orElseThrow();
        assertEquals("executed", approval.getStatus());
        assertNotNull(approval.getDecidedAt());
        assertNotNull(approval.getExecutedAt());

        Plan plan = planRepository.findByEventId(event.getId()).orElseThrow();
        assertEquals(PlanStatus.DRAFT, plan.getStatus());

        List<String> auditTypesAsc = jdbcTemplate.queryForList(
                "SELECT event_type FROM agent_audit WHERE event_id = ? ORDER BY created_at ASC",
                String.class,
                event.getId()
        );
        assertEquals(List.of("proposed", "approved", "executed"), auditTypesAsc);
    }

    // d. approveWhenGenerateFailsMarksFailedAndReturns409
    @Test
    void testD_approveWhenGenerateFailsMarksFailedAndReturns409() throws Exception {
        Event emptyEvent = createEmptyEvent();
        UUID approvalId = proposeViaChat(emptyEvent.getId());

        mockMvc.perform(post("/api/agent/approvals/{id}/approve", approvalId)
                        .header("X-Requested-With", "EvenTra")
                        .cookie(organiserCookie))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error", is("Nothing to assign")));

        AgentApproval approval = approvalRepository.findById(approvalId).orElseThrow();
        assertEquals("failed", approval.getStatus());
        assertNull(approval.getExecutedAt());

        assertTrue(planRepository.findByEventId(emptyEvent.getId()).isEmpty());

        List<String> auditTypesAsc = jdbcTemplate.queryForList(
                "SELECT event_type FROM agent_audit WHERE event_id = ? ORDER BY created_at ASC",
                String.class,
                emptyEvent.getId()
        );
        assertEquals("failed", auditTypesAsc.get(auditTypesAsc.size() - 1));
    }

    // e. rejectLeavesPlanUnchanged
    @Test
    void testE_rejectLeavesPlanUnchanged() throws Exception {
        UUID approvalId = proposeViaChat(event.getId());

        mockMvc.perform(post("/api/agent/approvals/{id}/reject", approvalId)
                        .header("X-Requested-With", "EvenTra")
                        .cookie(organiserCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is(approvalId.toString())))
                .andExpect(jsonPath("$.status", is("rejected")))
                .andExpect(jsonPath("$.decidedBy", is(organiser.getId().toString())))
                .andExpect(jsonPath("$.decidedAt").isNotEmpty());

        AgentApproval approval = approvalRepository.findById(approvalId).orElseThrow();
        assertEquals("rejected", approval.getStatus());
        assertNull(approval.getExecutedAt());

        assertTrue(planRepository.findByEventId(event.getId()).isEmpty());

        List<String> auditTypesAsc = jdbcTemplate.queryForList(
                "SELECT event_type FROM agent_audit WHERE event_id = ? ORDER BY created_at ASC",
                String.class,
                event.getId()
        );
        assertEquals(List.of("proposed", "rejected"), auditTypesAsc);
    }

    // f. decideTwiceReturns409FixedMessage
    @Test
    void testF_decideTwiceReturns409FixedMessage() throws Exception {
        UUID approvalId = proposeViaChat(event.getId());

        mockMvc.perform(post("/api/agent/approvals/{id}/approve", approvalId)
                        .header("X-Requested-With", "EvenTra")
                        .cookie(organiserCookie))
                .andExpect(status().isOk());

        int auditCountAfterFirst = auditRepository.findTop100ByEventIdOrderByCreatedAtDescIdDesc(event.getId()).size();

        mockMvc.perform(post("/api/agent/approvals/{id}/approve", approvalId)
                        .header("X-Requested-With", "EvenTra")
                        .cookie(organiserCookie))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error", is("Approval already decided")));

        mockMvc.perform(post("/api/agent/approvals/{id}/reject", approvalId)
                        .header("X-Requested-With", "EvenTra")
                        .cookie(organiserCookie))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error", is("Approval already decided")));

        AgentApproval approval = approvalRepository.findById(approvalId).orElseThrow();
        assertEquals("executed", approval.getStatus());
        assertEquals(auditCountAfterFirst, auditRepository.findTop100ByEventIdOrderByCreatedAtDescIdDesc(event.getId()).size());
    }

    // g. concurrentDoubleApproveExecutesOnce
    @Test
    void testG_concurrentDoubleApproveExecutesOnce() throws Exception {
        UUID approvalId = proposeViaChat(event.getId());

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);

            Future<MvcResult> f1 = pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                return mockMvc.perform(post("/api/agent/approvals/{id}/approve", approvalId)
                                .header("X-Requested-With", "EvenTra")
                                .cookie(organiserCookie))
                        .andReturn();
            });

            Future<MvcResult> f2 = pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                return mockMvc.perform(post("/api/agent/approvals/{id}/approve", approvalId)
                                .header("X-Requested-With", "EvenTra")
                                .cookie(organiserCookie))
                        .andReturn();
            });

            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();

            MvcResult r1 = f1.get(15, TimeUnit.SECONDS);
            MvcResult r2 = f2.get(15, TimeUnit.SECONDS);

            int s1 = r1.getResponse().getStatus();
            int s2 = r2.getResponse().getStatus();
            List<Integer> statuses = List.of(Math.min(s1, s2), Math.max(s1, s2));
            assertEquals(List.of(200, 409), statuses);

            Integer executedAudits = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM agent_audit WHERE event_id = ? AND event_type = 'executed'",
                    Integer.class,
                    event.getId()
            );
            assertEquals(1, executedAudits);

            Integer planCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM plans WHERE event_id = ?",
                    Integer.class,
                    event.getId()
            );
            assertEquals(1, planCount);
        } finally {
            pool.shutdownNow();
        }
    }

    // h. volunteerRoleGets403OnAllFourEndpoints
    @Test
    void testH_volunteerRoleGets403OnAllFourEndpoints() throws Exception {
        UUID approvalId = UUID.randomUUID();

        mockMvc.perform(get("/api/agent/approvals")
                        .param("eventId", event.getId().toString())
                        .cookie(volunteerCookie))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/agent/approvals/{id}/approve", approvalId)
                        .header("X-Requested-With", "EvenTra")
                        .cookie(volunteerCookie))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/agent/approvals/{id}/reject", approvalId)
                        .header("X-Requested-With", "EvenTra")
                        .cookie(volunteerCookie))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/agent/audit")
                        .param("eventId", event.getId().toString())
                        .cookie(volunteerCookie))
                .andExpect(status().isForbidden());
    }

    // i. unauthenticatedGets401
    @Test
    void testI_unauthenticatedGets401() throws Exception {
        UUID approvalId = UUID.randomUUID();

        mockMvc.perform(get("/api/agent/approvals")
                        .param("eventId", event.getId().toString()))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/agent/approvals/{id}/approve", approvalId)
                        .header("X-Requested-With", "EvenTra"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/agent/approvals/{id}/reject", approvalId)
                        .header("X-Requested-With", "EvenTra"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/agent/audit")
                        .param("eventId", event.getId().toString()))
                .andExpect(status().isUnauthorized());
    }

    // j. unknownApprovalReturns404
    @Test
    void testJ_unknownApprovalReturns404() throws Exception {
        UUID unknownId = UUID.randomUUID();

        mockMvc.perform(post("/api/agent/approvals/{id}/approve", unknownId)
                        .header("X-Requested-With", "EvenTra")
                        .cookie(organiserCookie))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error", is("Approval not found")));

        mockMvc.perform(post("/api/agent/approvals/{id}/reject", unknownId)
                        .header("X-Requested-With", "EvenTra")
                        .cookie(organiserCookie))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error", is("Approval not found")));
    }

    // k. listAndAuditScopedToEventAndOrderedNewestFirst
    @Test
    void testK_listAndAuditScopedToEventAndOrderedNewestFirst() throws Exception {
        Event event2 = createEmptyEvent();

        UUID app1 = proposeViaChat(event.getId());
        mockMvc.perform(post("/api/agent/approvals/{id}/reject", app1)
                        .header("X-Requested-With", "EvenTra")
                        .cookie(organiserCookie))
                .andExpect(status().isOk());
        UUID app2 = proposeViaChat(event.getId());

        UUID otherApp = proposeViaChat(event2.getId());

        // Check GET /api/agent/approvals?eventId=event1 -> [app2, app1]
        String approvalsJson = mockMvc.perform(get("/api/agent/approvals")
                        .param("eventId", event.getId().toString())
                        .cookie(organiserCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andReturn().getResponse().getContentAsString();

        JsonNode approvalsNode = objectMapper.readTree(approvalsJson);
        assertEquals(app2.toString(), approvalsNode.get(0).get("id").asText());
        assertEquals(app1.toString(), approvalsNode.get(1).get("id").asText());

        // Check GET /api/agent/approvals?eventId=event2 -> [otherApp]
        mockMvc.perform(get("/api/agent/approvals")
                        .param("eventId", event2.getId().toString())
                        .cookie(organiserCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id", is(otherApp.toString())));

        // Check GET /api/agent/audit?eventId=event1 -> newest first: [proposed(app2), rejected(app1), proposed(app1)]
        List<AgentAudit> expectedAudits = auditRepository.findTop100ByEventIdOrderByCreatedAtDescIdDesc(event.getId());
        assertEquals(3, expectedAudits.size());

        String auditJson = mockMvc.perform(get("/api/agent/audit")
                        .param("eventId", event.getId().toString())
                        .cookie(organiserCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andReturn().getResponse().getContentAsString();

        JsonNode auditNode = objectMapper.readTree(auditJson);
        for (int i = 0; i < 3; i++) {
            assertEquals(expectedAudits.get(i).getId().toString(), auditNode.get(i).get("id").asText());
        }
        assertEquals("proposed", auditNode.get(0).get("eventType").asText());
        assertEquals(app2.toString(), auditNode.get(0).get("approvalId").asText());
        assertEquals("rejected", auditNode.get(1).get("eventType").asText());
        assertEquals(app1.toString(), auditNode.get(1).get("approvalId").asText());
        assertEquals("proposed", auditNode.get(2).get("eventType").asText());
        assertEquals(app1.toString(), auditNode.get(2).get("approvalId").asText());
    }

    // l. missingEventIdParamReturns400
    @Test
    void testL_missingEventIdParamReturns400() throws Exception {
        mockMvc.perform(get("/api/agent/approvals")
                        .cookie(organiserCookie))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/agent/audit")
                        .cookie(organiserCookie))
                .andExpect(status().isBadRequest());
    }

    // m. proposalNeverRunsWhenChatFails
    @Test
    void testM_proposalNeverRunsWhenChatFails() throws Exception {
        fakeLlmClient.setFailure(new LlmUnavailableException());

        ChatRequest request = new ChatRequest(
                event.getId(),
                List.of(new ChatMessage("user", "Generate plan"))
        );

        mockMvc.perform(post("/api/agent/chat")
                        .header("X-Requested-With", "EvenTra")
                        .cookie(organiserCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error", is("Assistant unavailable")));

        assertTrue(approvalRepository.findTop50ByEventIdOrderByCreatedAtDescIdDesc(event.getId()).isEmpty());
        assertTrue(auditRepository.findTop100ByEventIdOrderByCreatedAtDescIdDesc(event.getId()).isEmpty());
    }

    // n. partialUniqueIndexAllowsNewProposalAfterDecision
    @Test
    void testN_partialUniqueIndexAllowsNewProposalAfterDecision() throws Exception {
        UUID firstId = proposeViaChat(event.getId());

        mockMvc.perform(post("/api/agent/approvals/{id}/reject", firstId)
                        .header("X-Requested-With", "EvenTra")
                        .cookie(organiserCookie))
                .andExpect(status().isOk());

        UUID secondId = proposeViaChat(event.getId());
        assertTrue(!firstId.equals(secondId));

        List<AgentApproval> approvals = approvalRepository.findTop50ByEventIdOrderByCreatedAtDescIdDesc(event.getId());
        assertEquals(2, approvals.size());
        assertEquals("pending", approvals.get(0).getStatus());
        assertEquals("rejected", approvals.get(1).getStatus());
    }
}

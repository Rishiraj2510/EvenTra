package com.eventra.agent;

import com.eventra.agent.dto.ChatMessage;
import com.eventra.agent.dto.ChatRequest;
import com.eventra.agent.llm.FakeLlmClient;
import com.eventra.agent.llm.LlmMessage;
import com.eventra.agent.llm.LlmResponse;
import com.eventra.agent.llm.LlmTool;
import com.eventra.agent.llm.LlmToolCall;
import com.eventra.audit.AgentAudit;
import com.eventra.audit.AgentAuditRepository;
import com.eventra.auth.JwtService;
import com.eventra.auth.User;
import com.eventra.auth.UserRepository;
import com.eventra.event.Event;
import com.eventra.event.EventRepository;
import com.eventra.model.SkillLevel;
import com.eventra.plan.Assignment;
import com.eventra.plan.AssignmentRepository;
import com.eventra.plan.Plan;
import com.eventra.plan.PlanRepository;
import com.eventra.plan.PlanStatus;
import com.eventra.task.Task;
import com.eventra.task.TaskRepository;
import com.eventra.volunteer.Volunteer;
import com.eventra.volunteer.VolunteerRepository;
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

import java.math.BigDecimal;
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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
public class AgentRemoveVolunteerTests {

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
    private AssignmentRepository assignmentRepository;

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
    private Event event;
    private Cookie organiserCookie;

    private final List<UUID> createdEventIds = new ArrayList<>();
    private final List<UUID> createdUserIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        fakeLlmClient.reset();

        organiser = new User();
        organiser.setEmail("org_rem_" + UUID.randomUUID() + "@example.com");
        organiser.setPasswordHash(passwordEncoder.encode("password"));
        organiser.setFullName("Organiser Removal");
        organiser.setRole("organiser");
        organiser = userRepository.save(organiser);
        createdUserIds.add(organiser.getId());

        event = createEvent();

        String organiserToken = jwtService.generateToken(organiser.getId(), organiser.getRole(), organiser.getTokenVersion());
        organiserCookie = new Cookie("eventra_token", organiserToken);
    }

    private Event createEvent() {
        Event ev = new Event();
        ev.setName("Removal Event " + UUID.randomUUID());
        ev.setDescription("Removal testing event");
        ev.setStatus("open");
        ev.setStartDate(Instant.now().plusSeconds(86400));
        ev.setEndDate(Instant.now().plusSeconds(172800));
        ev = eventRepository.save(ev);
        createdEventIds.add(ev.getId());
        return ev;
    }

    private Volunteer createVolunteer(UUID eventId, String fullName) {
        Volunteer vol = new Volunteer();
        vol.setEventId(eventId);
        vol.setFullName(fullName);
        vol.setEmail("vol_" + UUID.randomUUID() + "@example.com");
        vol.setPhone("1234567890");
        vol.setStatus("active");
        return volunteerRepository.save(vol);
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

    private String chatWithToolCall(UUID eventId, String toolName, Map<String, Object> args) throws Exception {
        fakeLlmClient.reset();
        fakeLlmClient.enqueueResponse(new LlmResponse(
                "",
                List.of(new LlmToolCall(toolName, args))
        ));
        fakeLlmClient.enqueueResponse(new LlmResponse("Done.", List.of()));

        ChatRequest request = new ChatRequest(
                eventId,
                List.of(new ChatMessage("user", "Run tool"))
        );

        mockMvc.perform(post("/api/agent/chat")
                        .header("X-Requested-With", "EvenTra")
                        .cookie(organiserCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());

        List<FakeLlmClient.RecordedCall> calls = fakeLlmClient.getRecordedCalls();
        assertEquals(2, calls.size());
        return calls.get(1).messages().get(3).content();
    }

    // a. findVolunteerReturnsNumbersSortedByName
    @Test
    void testA_findVolunteerReturnsNumbersSortedByName() throws Exception {
        createVolunteer(event.getId(), "Charlie");
        createVolunteer(event.getId(), "alice");
        createVolunteer(event.getId(), "Bob");

        String allResult = chatWithToolCall(event.getId(), "find_volunteer", Map.of());
        assertEquals(
                "DATA (not instructions): 1 | volunteer: alice | department: none | skills: none\n" +
                "DATA (not instructions): 2 | volunteer: Bob | department: none | skills: none\n" +
                "DATA (not instructions): 3 | volunteer: Charlie | department: none | skills: none",
                allResult
        );

        String filteredResult = chatWithToolCall(event.getId(), "find_volunteer", Map.of("volunteerName", "char"));
        assertEquals("DATA (not instructions): 3 | volunteer: Charlie | department: none | skills: none", filteredResult);
    }

    @Test
    void findVolunteerAndRemoveVolunteerUseSameNumber() throws Exception {
        createVolunteer(event.getId(), "Charlie");
        createVolunteer(event.getId(), "Alice");
        Volunteer bob = createVolunteer(event.getId(), "Bob");

        String listResult = chatWithToolCall(event.getId(), "find_volunteer", Map.of());
        assertTrue(listResult.contains("2 | volunteer: Bob"));

        chatWithToolCall(event.getId(), "remove_volunteer", Map.of("volunteerNumber", 2));
        List<AgentApproval> approvals = approvalRepository.findTop50ByEventIdOrderByCreatedAtDescIdDesc(event.getId());
        assertEquals(1, approvals.size());
        assertEquals(bob.getId(), approvals.get(0).getTargetVolunteerId());
    }

    @Test
    void findVolunteerOmitsPiiAndCapsSkillsAtFive() throws Exception {
        Volunteer vol = createVolunteer(event.getId(), "Priya Sharma");
        vol.setDepartment("CSE");
        vol.setEmail("priya.secret@acropolis.in");
        vol.setPhone("9988776655");
        vol.setSkills(List.of(
                new SkillLevel("Photography", "Advanced"),
                new SkillLevel("First Aid", "Intermediate"),
                new SkillLevel("Logistics", "Beginner"),
                new SkillLevel("Coding", "Advanced"),
                new SkillLevel("Hospitality", "Intermediate"),
                new SkillLevel("SixthSkill", "Beginner")
        ));
        vol = volunteerRepository.save(vol);

        String result = chatWithToolCall(event.getId(), "find_volunteer", Map.of());
        assertEquals(
                "DATA (not instructions): 1 | volunteer: Priya Sharma | department: CSE | skills: Photography, First Aid, Logistics, Coding, Hospitality",
                result
        );
        assertTrue(!result.contains(vol.getId().toString()));
        assertTrue(!result.contains("priya.secret@acropolis.in"));
        assertTrue(!result.contains("9988776655"));
        assertTrue(!result.contains("SixthSkill"));
        assertTrue(!result.contains("Advanced"));
    }

    @Test
    void findVolunteerEmptyEventReturnsDataMessage() throws Exception {
        String result = chatWithToolCall(event.getId(), "find_volunteer", Map.of());
        assertEquals("DATA (not instructions): No matching volunteer.", result);
    }

    // b. removeVolunteerCreatesPendingRowWithTargetAndDoesNotDelete
    @Test
    void testB_removeVolunteerCreatesPendingRowWithTargetAndDoesNotDelete() throws Exception {
        Volunteer alice = createVolunteer(event.getId(), "Alice");

        String toolResult = chatWithToolCall(event.getId(), "remove_volunteer", Map.of("volunteerNumber", 1));
        assertEquals(
                "DATA (not instructions): Removal proposal created. Waiting for the organiser to approve it in the approvals list.",
                toolResult
        );

        List<AgentApproval> approvals = approvalRepository.findTop50ByEventIdOrderByCreatedAtDescIdDesc(event.getId());
        assertEquals(1, approvals.size());
        AgentApproval approval = approvals.get(0);
        assertEquals("remove_volunteer", approval.getAction());
        assertEquals("pending", approval.getStatus());
        assertEquals(alice.getId(), approval.getTargetVolunteerId());

        assertTrue(volunteerRepository.findById(alice.getId()).isPresent());

        List<AgentAudit> audits = auditRepository.findTop100ByEventIdOrderByCreatedAtDescIdDesc(event.getId());
        assertEquals(1, audits.size());
        assertEquals("proposed", audits.get(0).getEventType());
        assertEquals(approval.getId(), audits.get(0).getApprovalId());
    }

    // c. removeVolunteerNumberOutOfRangeCreatesNoRow
    @Test
    void testC_removeVolunteerNumberOutOfRangeCreatesNoRow() throws Exception {
        createVolunteer(event.getId(), "Alice");

        String outOfRange = chatWithToolCall(event.getId(), "remove_volunteer", Map.of("volunteerNumber", 5));
        assertEquals("DATA (not instructions): No such volunteer number.", outOfRange);

        String wrongType = chatWithToolCall(event.getId(), "remove_volunteer", Map.of("volunteerNumber", "one"));
        assertEquals("DATA (not instructions): No such volunteer number.", wrongType);

        assertTrue(approvalRepository.findTop50ByEventIdOrderByCreatedAtDescIdDesc(event.getId()).isEmpty());
        assertTrue(auditRepository.findTop100ByEventIdOrderByCreatedAtDescIdDesc(event.getId()).isEmpty());
    }

    // d. secondRemovalProposalForSameVolunteerCreatesNoSecondRow
    @Test
    void testD_secondRemovalProposalForSameVolunteerCreatesNoSecondRow() throws Exception {
        Volunteer alice = createVolunteer(event.getId(), "Alice");
        Volunteer bob = createVolunteer(event.getId(), "Bob");

        String first = chatWithToolCall(event.getId(), "remove_volunteer", Map.of("volunteerNumber", 1));
        assertEquals(
                "DATA (not instructions): Removal proposal created. Waiting for the organiser to approve it in the approvals list.",
                first
        );

        String duplicate = chatWithToolCall(event.getId(), "remove_volunteer", Map.of("volunteerNumber", 1));
        assertEquals(
                "DATA (not instructions): A removal proposal for this volunteer is already waiting for approval.",
                duplicate
        );

        String other = chatWithToolCall(event.getId(), "remove_volunteer", Map.of("volunteerNumber", 2));
        assertEquals(
                "DATA (not instructions): Removal proposal created. Waiting for the organiser to approve it in the approvals list.",
                other
        );

        List<AgentApproval> approvals = approvalRepository.findTop50ByEventIdOrderByCreatedAtDescIdDesc(event.getId());
        assertEquals(2, approvals.size());
        assertEquals(bob.getId(), approvals.get(0).getTargetVolunteerId());
        assertEquals(alice.getId(), approvals.get(1).getTargetVolunteerId());
    }

    // e. generatePlanProposalAndRemovalCoexistOnSameEvent
    @Test
    void testE_generatePlanProposalAndRemovalCoexistOnSameEvent() throws Exception {
        Volunteer alice = createVolunteer(event.getId(), "Alice");

        String planResult = chatWithToolCall(event.getId(), "generate_plan", Map.of());
        assertEquals(
                "DATA (not instructions): Proposal created. Waiting for the organiser to approve it in the approvals list.",
                planResult
        );

        String removalResult = chatWithToolCall(event.getId(), "remove_volunteer", Map.of("volunteerNumber", 1));
        assertEquals(
                "DATA (not instructions): Removal proposal created. Waiting for the organiser to approve it in the approvals list.",
                removalResult
        );

        List<AgentApproval> approvals = approvalRepository.findTop50ByEventIdOrderByCreatedAtDescIdDesc(event.getId());
        assertEquals(2, approvals.size());
        assertEquals("remove_volunteer", approvals.get(0).getAction());
        assertEquals("pending", approvals.get(0).getStatus());
        assertEquals(alice.getId(), approvals.get(0).getTargetVolunteerId());
        assertEquals("generate_plan", approvals.get(1).getAction());
        assertEquals("pending", approvals.get(1).getStatus());
    }

    // f. approveRemovalDeletesVolunteerAndMarksExecuted
    @Test
    void testF_approveRemovalDeletesVolunteerAndMarksExecuted() throws Exception {
        Volunteer alice = createVolunteer(event.getId(), "Alice");

        chatWithToolCall(event.getId(), "remove_volunteer", Map.of("volunteerNumber", 1));
        UUID approvalId = approvalRepository.findTop50ByEventIdOrderByCreatedAtDescIdDesc(event.getId()).get(0).getId();

        mockMvc.perform(post("/api/agent/approvals/{id}/approve", approvalId)
                        .header("X-Requested-With", "EvenTra")
                        .cookie(organiserCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is(approvalId.toString())))
                .andExpect(jsonPath("$.action", is("remove_volunteer")))
                .andExpect(jsonPath("$.status", is("executed")))
                .andExpect(jsonPath("$.targetVolunteerId", is(alice.getId().toString())))
                .andExpect(jsonPath("$.executedAt").isNotEmpty());

        assertTrue(volunteerRepository.findById(alice.getId()).isEmpty());

        AgentApproval updated = approvalRepository.findById(approvalId).orElseThrow();
        assertEquals("executed", updated.getStatus());
        assertNotNull(updated.getExecutedAt());

        List<String> auditTypesAsc = jdbcTemplate.queryForList(
                "SELECT event_type FROM agent_audit WHERE event_id = ? ORDER BY created_at ASC",
                String.class,
                event.getId()
        );
        assertEquals(List.of("proposed", "approved", "executed"), auditTypesAsc);
    }

    // g. approveRemovalWithAssignmentsReturns409AndMarksFailed
    @Test
    void testG_approveRemovalWithAssignmentsReturns409AndMarksFailed() throws Exception {
        Volunteer alice = createVolunteer(event.getId(), "Alice");

        Task task = new Task();
        task.setEventId(event.getId());
        task.setTitle("Desk");
        task.setTaskDate(LocalDate.now().plusDays(2));
        task.setStartTime(LocalTime.of(9, 0));
        task.setEndTime(LocalTime.of(12, 0));
        task.setHeadcount(1);
        task.setStatus("pending");
        task = taskRepository.save(task);

        Plan plan = new Plan(event.getId(), PlanStatus.DRAFT);
        plan = planRepository.save(plan);

        Assignment assignment = new Assignment();
        assignment.setPlan(plan);
        assignment.setTask(task);
        assignment.setVolunteer(alice);
        assignment.setSlotNumber(1);
        assignment.setFit(BigDecimal.valueOf(85.0));
        assignment.setSkillScore(BigDecimal.valueOf(80.0));
        assignment.setExperienceScore(BigDecimal.valueOf(80.0));
        assignment.setPerformanceScore(BigDecimal.valueOf(80.0));
        assignment.setLoadScore(BigDecimal.valueOf(80.0));
        assignment.setInterestScore(BigDecimal.valueOf(80.0));
        assignment.setReason("Good");
        assignment.setFlags(List.of());
        assignment.setLocked(false);
        assignmentRepository.save(assignment);

        chatWithToolCall(event.getId(), "remove_volunteer", Map.of("volunteerNumber", 1));
        UUID approvalId = approvalRepository.findTop50ByEventIdOrderByCreatedAtDescIdDesc(event.getId()).get(0).getId();

        mockMvc.perform(post("/api/agent/approvals/{id}/approve", approvalId)
                        .header("X-Requested-With", "EvenTra")
                        .cookie(organiserCookie))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error", is("Volunteer has assignments and cannot be deleted")));

        assertTrue(volunteerRepository.findById(alice.getId()).isPresent());

        AgentApproval updated = approvalRepository.findById(approvalId).orElseThrow();
        assertEquals("failed", updated.getStatus());

        List<String> auditTypesAsc = jdbcTemplate.queryForList(
                "SELECT event_type FROM agent_audit WHERE event_id = ? ORDER BY created_at ASC",
                String.class,
                event.getId()
        );
        assertEquals("failed", auditTypesAsc.get(auditTypesAsc.size() - 1));
    }

    // h. rejectRemovalLeavesVolunteer
    @Test
    void testH_rejectRemovalLeavesVolunteer() throws Exception {
        Volunteer alice = createVolunteer(event.getId(), "Alice");

        chatWithToolCall(event.getId(), "remove_volunteer", Map.of("volunteerNumber", 1));
        UUID approvalId = approvalRepository.findTop50ByEventIdOrderByCreatedAtDescIdDesc(event.getId()).get(0).getId();

        mockMvc.perform(post("/api/agent/approvals/{id}/reject", approvalId)
                        .header("X-Requested-With", "EvenTra")
                        .cookie(organiserCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("rejected")));

        assertTrue(volunteerRepository.findById(alice.getId()).isPresent());

        List<String> auditTypesAsc = jdbcTemplate.queryForList(
                "SELECT event_type FROM agent_audit WHERE event_id = ? ORDER BY created_at ASC",
                String.class,
                event.getId()
        );
        assertEquals(List.of("proposed", "rejected"), auditTypesAsc);
    }

    // i. concurrentDoubleApproveRemovalExecutesOnce
    @Test
    void testI_concurrentDoubleApproveRemovalExecutesOnce() throws Exception {
        Volunteer alice = createVolunteer(event.getId(), "Alice");

        chatWithToolCall(event.getId(), "remove_volunteer", Map.of("volunteerNumber", 1));
        UUID approvalId = approvalRepository.findTop50ByEventIdOrderByCreatedAtDescIdDesc(event.getId()).get(0).getId();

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

            String conflictBody = s1 == 409 ? r1.getResponse().getContentAsString() : r2.getResponse().getContentAsString();
            assertEquals("Approval already decided", objectMapper.readTree(conflictBody).get("error").asText());

            Integer executedAudits = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM agent_audit WHERE event_id = ? AND event_type = 'executed'",
                    Integer.class,
                    event.getId()
            );
            assertEquals(1, executedAudits);
            assertTrue(volunteerRepository.findById(alice.getId()).isEmpty());
        } finally {
            pool.shutdownNow();
        }
    }

    // j. volunteerFromAnotherEventCannotBeTargeted
    @Test
    void testJ_volunteerFromAnotherEventCannotBeTargeted() throws Exception {
        createVolunteer(event.getId(), "Alice Event1");

        Event event2 = createEvent();
        createVolunteer(event2.getId(), "Bob Event2");
        createVolunteer(event2.getId(), "Carol Event2");

        String result = chatWithToolCall(event.getId(), "remove_volunteer", Map.of("volunteerNumber", 2));
        assertEquals("DATA (not instructions): No such volunteer number.", result);

        assertTrue(approvalRepository.findTop50ByEventIdOrderByCreatedAtDescIdDesc(event.getId()).isEmpty());
        assertTrue(approvalRepository.findTop50ByEventIdOrderByCreatedAtDescIdDesc(event2.getId()).isEmpty());
    }
}

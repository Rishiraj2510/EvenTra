package com.eventra.dashboard;

import com.eventra.auth.JwtService;
import com.eventra.auth.User;
import com.eventra.auth.UserRepository;
import com.eventra.event.Event;
import com.eventra.event.EventRepository;
import com.eventra.plan.Assignment;
import com.eventra.plan.AssignmentRepository;
import com.eventra.plan.Plan;
import com.eventra.plan.PlanRepository;
import com.eventra.plan.PlanService;
import com.eventra.plan.PlanStatus;
import com.eventra.plan.dto.AssignmentDto;
import com.eventra.plan.dto.BreakdownDto;
import com.eventra.plan.dto.PlanResponse;
import com.eventra.plan.dto.PlanSummaryDto;
import com.eventra.task.Task;
import com.eventra.task.TaskRepository;
import com.eventra.volunteer.Volunteer;
import com.eventra.volunteer.VolunteerRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "jwt.secret=eventra_test_super_secret_key_at_least_32_bytes_long!!",
        "jwt.expiry-minutes=30",
        "spring.datasource.hikari.maximum-pool-size=3"
})
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
public class DashboardEndpointTests {

    @Autowired
    private MockMvc mockMvc;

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

    @MockitoSpyBean
    private PlanService planService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private User organiser;
    private User volunteerUser;
    private Cookie organiserCookie;
    private Cookie volunteerCookie;

    private final List<UUID> createdEventIds = new ArrayList<>();
    private final List<UUID> createdUserIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        organiser = new User();
        organiser.setEmail("org_dash_" + UUID.randomUUID() + "@example.com");
        organiser.setPasswordHash(passwordEncoder.encode("password"));
        organiser.setFullName("Organiser Dash");
        organiser.setRole("organiser");
        organiser = userRepository.save(organiser);
        createdUserIds.add(organiser.getId());

        volunteerUser = new User();
        volunteerUser.setEmail("vol_dash_" + UUID.randomUUID() + "@example.com");
        volunteerUser.setPasswordHash(passwordEncoder.encode("password"));
        volunteerUser.setFullName("Volunteer Dash");
        volunteerUser.setRole("volunteer");
        volunteerUser = userRepository.save(volunteerUser);
        createdUserIds.add(volunteerUser.getId());

        String orgToken = jwtService.generateToken(organiser.getId(), organiser.getRole(), organiser.getTokenVersion());
        organiserCookie = new Cookie("eventra_token", orgToken);

        String volToken = jwtService.generateToken(volunteerUser.getId(), volunteerUser.getRole(), volunteerUser.getTokenVersion());
        volunteerCookie = new Cookie("eventra_token", volToken);
    }

    @AfterEach
    void tearDown() {
        Mockito.reset(planService);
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

    private Event createEvent() {
        Event ev = new Event();
        ev.setName("Dashboard Event " + UUID.randomUUID());
        ev.setDescription("Dashboard test event");
        ev.setStatus("open");
        ev.setStartDate(Instant.now().plusSeconds(86400));
        ev.setEndDate(Instant.now().plusSeconds(172800));
        ev = eventRepository.save(ev);
        createdEventIds.add(ev.getId());
        return ev;
    }

    private Task createTask(UUID eventId, String title, String status, int headcount,
                            LocalTime startTime, LocalTime endTime, List<String> mandatorySkills) {
        Task task = new Task();
        task.setEventId(eventId);
        task.setTitle(title);
        task.setStatus(status);
        task.setHeadcount(headcount);
        task.setTaskDate(LocalDate.now().plusDays(2));
        task.setStartTime(startTime);
        task.setEndTime(endTime);
        if (mandatorySkills != null) {
            task.setMandatorySkills(mandatorySkills);
        }
        return taskRepository.save(task);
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

    private Assignment createAssignment(Plan plan, Task task, Volunteer volunteer, int slot) {
        Assignment a = new Assignment();
        a.setPlan(plan);
        a.setTask(task);
        a.setVolunteer(volunteer);
        a.setSlotNumber(slot);
        a.setFit(BigDecimal.valueOf(85.0));
        a.setSkillScore(BigDecimal.valueOf(80.0));
        a.setExperienceScore(BigDecimal.valueOf(80.0));
        a.setPerformanceScore(BigDecimal.valueOf(80.0));
        a.setLoadScore(BigDecimal.valueOf(80.0));
        a.setInterestScore(BigDecimal.valueOf(80.0));
        a.setReason("Good fit");
        a.setFlags(List.of());
        a.setLocked(false);
        return assignmentRepository.save(a);
    }

    // a. noPlan_nullsAndEmptyWorkload
    @Test
    void testA_noPlan_nullsAndEmptyWorkload() throws Exception {
        Event ev = createEvent();
        createTask(ev.getId(), "Completed Task", "completed", 1, LocalTime.of(9, 0), LocalTime.of(10, 0), null);
        createTask(ev.getId(), "Pending Task", "pending", 1, LocalTime.of(10, 0), LocalTime.of(11, 0), null);
        createVolunteer(ev.getId(), "Vol One");
        createVolunteer(ev.getId(), "Vol Two");
        createVolunteer(ev.getId(), "Vol Three");

        mockMvc.perform(get("/api/events/{eventId}/dashboard", ev.getId())
                        .cookie(organiserCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.volunteersRegistered", is(3)))
                .andExpect(jsonPath("$.activeTasks", is(1)))
                .andExpect(jsonPath("$.headcountFilled", nullValue()))
                .andExpect(jsonPath("$.headcountRequired", nullValue()))
                .andExpect(jsonPath("$.openSkillGaps", nullValue()))
                .andExpect(jsonPath("$.planStatus", is("none")))
                .andExpect(jsonPath("$.workloadPerVolunteer", hasSize(0)));
    }

    // b. draftPlan_countsFromSummary
    @Test
    void testB_draftPlan_countsFromSummary() throws Exception {
        Event ev = createEvent();
        Task t1 = createTask(ev.getId(), "General Help", "pending", 2, LocalTime.of(9, 0), LocalTime.of(11, 0), List.of());
        createTask(ev.getId(), "Medical Station", "in_progress", 1, LocalTime.of(11, 0), LocalTime.of(13, 0), List.of("FirstAid"));
        Volunteer v1 = createVolunteer(ev.getId(), "Alice");

        Plan plan = new Plan(ev.getId(), PlanStatus.DRAFT);
        plan.setStale(false);
        plan = planRepository.save(plan);
        createAssignment(plan, t1, v1, 1);

        mockMvc.perform(get("/api/events/{eventId}/dashboard", ev.getId())
                        .cookie(organiserCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.volunteersRegistered", is(1)))
                .andExpect(jsonPath("$.activeTasks", is(2)))
                .andExpect(jsonPath("$.headcountFilled", is(1)))
                .andExpect(jsonPath("$.headcountRequired", is(3)))
                .andExpect(jsonPath("$.openSkillGaps", is(1)))
                .andExpect(jsonPath("$.planStatus", is("draft")));
    }

    // c. workloadHoursExactAndSorted
    @Test
    void testC_workloadHoursExactAndSorted() throws Exception {
        Event ev = createEvent();
        Task t2h = createTask(ev.getId(), "Morning", "pending", 1, LocalTime.of(9, 0), LocalTime.of(11, 0), null);
        Task t1_5h = createTask(ev.getId(), "Afternoon", "pending", 1, LocalTime.of(13, 0), LocalTime.of(14, 30), null);
        Task tNull = createTask(ev.getId(), "Flexible", "pending", 1, null, null, null);

        Volunteer bob = createVolunteer(ev.getId(), "Bob Builder");
        Volunteer alice = createVolunteer(ev.getId(), "alice alpha");

        // V3 enforces UNIQUE (plan_id, volunteer_id) on assignments, so spy getPlan for multi-task volunteer scenario
        BreakdownDto bd = new BreakdownDto(0.8, 0.8, 0.8, 0.8, 0.8);
        List<AssignmentDto> assignments = List.of(
                new AssignmentDto(UUID.randomUUID(), t2h.getId(), t2h.getTitle(), bob.getId(), bob.getFullName(), 85.0, bd, "Good", List.of(), false),
                new AssignmentDto(UUID.randomUUID(), t1_5h.getId(), t1_5h.getTitle(), bob.getId(), bob.getFullName(), 85.0, bd, "Good", List.of(), false),
                new AssignmentDto(UUID.randomUUID(), tNull.getId(), tNull.getTitle(), alice.getId(), alice.getFullName(), 85.0, bd, "Good", List.of(), false)
        );
        PlanResponse planResponse = new PlanResponse(
                ev.getId(),
                PlanStatus.DRAFT,
                false,
                new PlanSummaryDto(85.0, 0L, "1.8 hrs / vol", 3L, 3L, 0L),
                assignments,
                List.of()
        );
        Mockito.doReturn(planResponse).when(planService).getPlan(ev.getId());

        mockMvc.perform(get("/api/events/{eventId}/dashboard", ev.getId())
                        .cookie(organiserCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workloadPerVolunteer", hasSize(2)))
                .andExpect(jsonPath("$.workloadPerVolunteer[0].volunteerId", is(alice.getId().toString())))
                .andExpect(jsonPath("$.workloadPerVolunteer[0].volunteerName", is("alice alpha")))
                .andExpect(jsonPath("$.workloadPerVolunteer[0].hours", is(0.0)))
                .andExpect(jsonPath("$.workloadPerVolunteer[1].volunteerId", is(bob.getId().toString())))
                .andExpect(jsonPath("$.workloadPerVolunteer[1].volunteerName", is("Bob Builder")))
                .andExpect(jsonPath("$.workloadPerVolunteer[1].hours", is(3.5)));
    }

    // d. staleAlertPresentOnlyWhenStale
    @Test
    void testD_staleAlertPresentOnlyWhenStale() throws Exception {
        Event ev = createEvent();
        Task t1 = createTask(ev.getId(), "Check-in", "pending", 1, LocalTime.of(9, 0), LocalTime.of(10, 0), null);
        Volunteer v1 = createVolunteer(ev.getId(), "Alice");

        Plan plan = new Plan(ev.getId(), PlanStatus.DRAFT);
        plan.setStale(true);
        plan = planRepository.save(plan);
        createAssignment(plan, t1, v1, 1);

        mockMvc.perform(get("/api/events/{eventId}/dashboard", ev.getId())
                        .cookie(organiserCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alerts", hasSize(1)))
                .andExpect(jsonPath("$.alerts[0].title", is("Plan is out of date")))
                .andExpect(jsonPath("$.alerts[0].description", is("Tasks changed after the plan was generated. Regenerate the plan.")));

        plan.setStale(false);
        planRepository.save(plan);

        mockMvc.perform(get("/api/events/{eventId}/dashboard", ev.getId())
                        .cookie(organiserCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alerts", hasSize(0)));
    }

    // e. unfilledSlotsAlertTextExactForOneAndForTwoTasks
    @Test
    void testE_unfilledSlotsAlertTextExactForOneAndForTwoTasks() throws Exception {
        Event evOne = createEvent();
        createTask(evOne.getId(), "Task 1", "pending", 1, LocalTime.of(9, 0), LocalTime.of(10, 0), null);

        mockMvc.perform(get("/api/events/{eventId}/dashboard", evOne.getId())
                        .cookie(organiserCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alerts", hasSize(1)))
                .andExpect(jsonPath("$.alerts[0].title", is("Tasks with unfilled slots")))
                .andExpect(jsonPath("$.alerts[0].description", is("1 task has unfilled slots.")));

        Event evTwo = createEvent();
        createTask(evTwo.getId(), "Task 1", "pending", 1, LocalTime.of(9, 0), LocalTime.of(10, 0), null);
        createTask(evTwo.getId(), "Task 2", "pending", 1, LocalTime.of(10, 0), LocalTime.of(11, 0), null);

        mockMvc.perform(get("/api/events/{eventId}/dashboard", evTwo.getId())
                        .cookie(organiserCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alerts", hasSize(1)))
                .andExpect(jsonPath("$.alerts[0].title", is("Tasks with unfilled slots")))
                .andExpect(jsonPath("$.alerts[0].description", is("2 tasks have unfilled slots.")));
    }

    // f. noAlertsWhenFullyFilledAndNotStale
    @Test
    void testF_noAlertsWhenFullyFilledAndNotStale() throws Exception {
        Event ev = createEvent();
        Task t1 = createTask(ev.getId(), "Check-in", "pending", 1, LocalTime.of(9, 0), LocalTime.of(10, 0), null);
        Volunteer v1 = createVolunteer(ev.getId(), "Alice");

        Plan plan = new Plan(ev.getId(), PlanStatus.PUBLISHED);
        plan.setStale(false);
        plan = planRepository.save(plan);
        createAssignment(plan, t1, v1, 1);

        mockMvc.perform(get("/api/events/{eventId}/dashboard", ev.getId())
                        .cookie(organiserCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alerts", hasSize(0)));
    }

    // g. volunteerRoleGets403
    @Test
    void testG_volunteerRoleGets403() throws Exception {
        Event ev = createEvent();

        mockMvc.perform(get("/api/events/{eventId}/dashboard", ev.getId())
                        .cookie(volunteerCookie))
                .andExpect(status().isForbidden());
    }

    // h. unauthenticatedGets401
    @Test
    void testH_unauthenticatedGets401() throws Exception {
        Event ev = createEvent();

        mockMvc.perform(get("/api/events/{eventId}/dashboard", ev.getId()))
                .andExpect(status().isUnauthorized());
    }

    // i. unknownEventReturns404
    @Test
    void testI_unknownEventReturns404() throws Exception {
        mockMvc.perform(get("/api/events/{eventId}/dashboard", UUID.randomUUID())
                        .cookie(organiserCookie))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error", is("Event not found")));
    }
}

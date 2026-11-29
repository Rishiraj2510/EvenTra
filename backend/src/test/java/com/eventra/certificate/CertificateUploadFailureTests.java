package com.eventra.certificate;

import com.eventra.auth.JwtService;
import com.eventra.auth.User;
import com.eventra.auth.UserRepository;
import com.eventra.certificate.storage.CertificateStorageService;
import com.eventra.event.Event;
import com.eventra.event.EventRepository;
import com.eventra.plan.Assignment;
import com.eventra.plan.AssignmentRepository;
import com.eventra.plan.Plan;
import com.eventra.plan.PlanRepository;
import com.eventra.plan.PlanStatus;
import com.eventra.task.Task;
import com.eventra.task.TaskRepository;
import com.eventra.volunteer.Volunteer;
import com.eventra.volunteer.VolunteerRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "jwt.secret=eventra_test_super_secret_key_at_least_32_bytes_long!!",
        "jwt.expiry-minutes=30",
        "spring.datasource.hikari.maximum-pool-size=3"
})
@AutoConfigureMockMvc
public class CertificateUploadFailureTests {

    private static final String CSRF_HEADER = "X-Requested-With";
    private static final String CSRF_VALUE = "EvenTra";

    @TempDir
    static Path sharedTempDir;

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("eventra.certificates.dir", () -> sharedTempDir.toAbsolutePath().toString());
    }

    @Autowired
    private MockMvc mockMvc;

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

    @SpyBean
    private CertificateRepository certificateRepository;

    @SpyBean
    private CertificateStorageService storageService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private User organiserUser;
    private Cookie organiserCookie;

    private final List<UUID> createdEventIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        User organiser = new User();
        organiser.setEmail("cert_fail_org_" + UUID.randomUUID() + "@example.com");
        organiser.setPasswordHash(passwordEncoder.encode("password"));
        organiser.setFullName("Cert Fail Organiser");
        organiser.setRole("organiser");
        organiserUser = userRepository.save(organiser);
        organiserCookie = new Cookie("eventra_token", jwtService.generateToken(organiserUser.getId(), organiserUser.getRole(), organiserUser.getTokenVersion()));
    }

    @AfterEach
    void tearDown() {
        Mockito.reset(certificateRepository, storageService);
        for (UUID eventId : createdEventIds) {
            jdbcTemplate.update("DELETE FROM certificates WHERE event_id = ?", eventId);
            jdbcTemplate.update("DELETE FROM feedback WHERE assignment_id IN (SELECT id FROM assignments WHERE plan_id IN (SELECT id FROM plans WHERE event_id = ?))", eventId);
            jdbcTemplate.update("DELETE FROM assignments WHERE plan_id IN (SELECT id FROM plans WHERE event_id = ?)", eventId);
            jdbcTemplate.update("DELETE FROM plans WHERE event_id = ?", eventId);
            jdbcTemplate.update("DELETE FROM tasks WHERE event_id = ?", eventId);
            jdbcTemplate.update("DELETE FROM volunteers WHERE event_id = ?", eventId);
            jdbcTemplate.update("DELETE FROM events WHERE id = ?", eventId);
        }
        createdEventIds.clear();
        if (organiserUser != null) {
            userRepository.deleteById(organiserUser.getId());
        }
    }

    private static class TestContext {
        Event event;
        Plan plan;
        Task task;
        Volunteer volunteer;
        Assignment assignment;
    }

    private TestContext createPublishedSetup() {
        Event event = new Event();
        event.setName("Cert Failure Test Event " + UUID.randomUUID());
        event.setDescription("Certificate failure test event");
        event.setStatus("open");
        event.setStartDate(Instant.now().plusSeconds(86400));
        event.setEndDate(Instant.now().plusSeconds(172800));
        event = eventRepository.save(event);
        createdEventIds.add(event.getId());

        Task task = new Task();
        task.setEventId(event.getId());
        task.setTitle("Setup Room");
        task.setTaskDate(LocalDate.now().plusDays(2));
        task.setStartTime(LocalTime.of(9, 0));
        task.setEndTime(LocalTime.of(12, 0));
        task.setHeadcount(1);
        task.setStatus("pending");
        task = taskRepository.save(task);

        Volunteer vol = new Volunteer();
        vol.setEventId(event.getId());
        vol.setFullName("Alice Failure");
        vol.setEmail("alice_" + UUID.randomUUID() + "@example.com");
        vol.setPhone("9876543210");
        vol.setStatus("active");
        vol = volunteerRepository.save(vol);

        Plan plan = new Plan(event.getId(), PlanStatus.PUBLISHED);
        plan.setStale(false);
        plan = planRepository.save(plan);

        Assignment assignment = new Assignment();
        assignment.setPlan(plan);
        assignment.setTask(task);
        assignment.setVolunteer(vol);
        assignment.setSlotNumber(1);
        assignment.setFit(BigDecimal.valueOf(90.0));
        assignment.setSkillScore(BigDecimal.valueOf(1.0));
        assignment.setExperienceScore(BigDecimal.valueOf(1.0));
        assignment.setPerformanceScore(BigDecimal.valueOf(1.0));
        assignment.setLoadScore(BigDecimal.valueOf(1.0));
        assignment.setInterestScore(BigDecimal.valueOf(1.0));
        assignment.setReason("Good fit");
        assignment.setFlags(List.of());
        assignment = assignmentRepository.save(assignment);

        TestContext ctx = new TestContext();
        ctx.event = event;
        ctx.plan = plan;
        ctx.task = task;
        ctx.volunteer = vol;
        ctx.assignment = assignment;
        return ctx;
    }

    private byte[] makePdfBytes(int size) {
        byte[] pdfHeader = "%PDF-1.4\n%EOF".getBytes();
        if (size <= pdfHeader.length) {
            return Arrays.copyOf(pdfHeader, size);
        }
        byte[] result = new byte[size];
        System.arraycopy(pdfHeader, 0, result, 0, pdfHeader.length);
        return result;
    }

    @Test
    void flushFailureDeletesNewFile() throws Exception {
        TestContext ctx = createPublishedSetup();
        byte[] pdfContent = makePdfBytes(100);
        MockMultipartFile file = new MockMultipartFile("file", "doc.pdf", "application/pdf", pdfContent);

        AtomicReference<String> recordedKey = new AtomicReference<>();

        doAnswer(invocation -> {
            String key = invocation.getArgument(0);
            recordedKey.set(key);
            return invocation.callRealMethod();
        }).when(storageService).storeFile(any(), any());

        doAnswer(invocation -> {
            String key = recordedKey.get();
            assertNotNull(key, "Storage key should have been recorded");
            assertTrue(Files.exists(storageService.resolveAndVerify(key)), "Recorded key's file must exist on disk before flush");
            throw new RuntimeException("Simulated flush failure");
        }).when(certificateRepository).saveAndFlush(any());

        mockMvc.perform(multipart(HttpMethod.PUT, "/api/events/{eventId}/certificates/{volunteerId}", ctx.event.getId(), ctx.volunteer.getId())
                        .file(file)
                        .cookie(organiserCookie)
                        .header(CSRF_HEADER, CSRF_VALUE))
                .andExpect(status().isInternalServerError());

        String key = recordedKey.get();
        assertNotNull(key, "Storage key should have been recorded");
        assertTrue(Files.notExists(storageService.resolveAndVerify(key)), "Recorded key's file must no longer exist after rollback");
        assertFalse(certificateRepository.existsByEventIdAndVolunteerId(ctx.event.getId(), ctx.volunteer.getId()));
    }

    @Test
    void storeFailureReturns500AndLeavesRowUnchanged() throws Exception {
        TestContext ctx = createPublishedSetup();

        // 1. Initial successful upload to establish an existing certificate row
        byte[] initialPdf = makePdfBytes(120);
        MockMultipartFile initialFile = new MockMultipartFile("file", "initial.pdf", "application/pdf", initialPdf);

        mockMvc.perform(multipart(HttpMethod.PUT, "/api/events/{eventId}/certificates/{volunteerId}", ctx.event.getId(), ctx.volunteer.getId())
                        .file(initialFile)
                        .cookie(organiserCookie)
                        .header(CSRF_HEADER, CSRF_VALUE))
                .andExpect(status().isOk());

        Certificate before = certificateRepository.findByEventIdAndVolunteerId(ctx.event.getId(), ctx.volunteer.getId()).orElseThrow();
        String originalStorageKey = before.getStorageKey();
        String originalContentType = before.getContentType();
        int originalSize = before.getSizeBytes();
        Instant originalUpdatedAt = before.getUpdatedAt();

        // 2. Second upload where storeFile throws IOException
        byte[] newPng = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3};
        MockMultipartFile secondFile = new MockMultipartFile("file", "second.png", "image/png", newPng);

        doThrow(new IOException("Simulated disk error")).when(storageService).storeFile(any(), any());

        mockMvc.perform(multipart(HttpMethod.PUT, "/api/events/{eventId}/certificates/{volunteerId}", ctx.event.getId(), ctx.volunteer.getId())
                        .file(secondFile)
                        .cookie(organiserCookie)
                        .header(CSRF_HEADER, CSRF_VALUE))
                .andExpect(status().isInternalServerError())
                .andExpect(content().json("{\"error\":\"Internal server error\"}", true));

        // 3. Verify the certificate row is identical to before
        Certificate after = certificateRepository.findByEventIdAndVolunteerId(ctx.event.getId(), ctx.volunteer.getId()).orElseThrow();
        assertEquals(originalStorageKey, after.getStorageKey());
        assertEquals(originalContentType, after.getContentType());
        assertEquals(originalSize, after.getSizeBytes());
        assertEquals(originalUpdatedAt, after.getUpdatedAt());
    }
}

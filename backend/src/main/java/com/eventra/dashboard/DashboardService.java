package com.eventra.dashboard;

import com.eventra.plan.PlanService;
import com.eventra.plan.PlanStatus;
import com.eventra.plan.dto.AssignmentDto;
import com.eventra.plan.dto.PlanResponse;
import com.eventra.task.Task;
import com.eventra.task.TaskRepository;
import com.eventra.volunteer.VolunteerRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class DashboardService {

    private static final Logger log = LoggerFactory.getLogger(DashboardService.class);

    private final PlanService planService;
    private final VolunteerRepository volunteerRepository;
    private final TaskRepository taskRepository;

    public DashboardService(
            PlanService planService,
            VolunteerRepository volunteerRepository,
            TaskRepository taskRepository
    ) {
        this.planService = planService;
        this.volunteerRepository = volunteerRepository;
        this.taskRepository = taskRepository;
    }

    @Transactional(readOnly = true)
    public DashboardResponse getDashboard(UUID eventId) {
        PlanResponse plan = planService.getPlan(eventId);

        long volunteersRegistered = volunteerRepository.countByEventId(eventId);
        long activeTasks = taskRepository.countByEventIdAndStatusNot(eventId, "completed");

        String planStatus = plan.status();
        Long headcountFilled;
        Long headcountRequired;
        Long openSkillGaps;
        List<WorkloadDto> workloadPerVolunteer;

        if (PlanStatus.NONE.equals(planStatus)) {
            headcountFilled = null;
            headcountRequired = null;
            openSkillGaps = null;
            workloadPerVolunteer = List.of();
        } else {
            headcountFilled = plan.summary().headcountFilled();
            headcountRequired = plan.summary().headcountRequired();
            openSkillGaps = plan.summary().skillGapCount();
            workloadPerVolunteer = computeWorkload(eventId, plan.assignments());
        }

        List<AlertDto> alerts = new ArrayList<>();
        if (plan.stale()) {
            alerts.add(new AlertDto(
                    "Plan is out of date",
                    "Tasks changed after the plan was generated. Regenerate the plan."
            ));
        }
        if (plan.skillGaps() != null && !plan.skillGaps().isEmpty()) {
            int n = plan.skillGaps().size();
            String description = (n == 1)
                    ? "1 task has unfilled slots."
                    : n + " tasks have unfilled slots.";
            alerts.add(new AlertDto("Tasks with unfilled slots", description));
        }

        log.info("Dashboard summary loaded: eventId={} volunteers={} activeTasks={} alerts={}",
                eventId, volunteersRegistered, activeTasks, alerts.size());

        return new DashboardResponse(
                volunteersRegistered,
                activeTasks,
                headcountFilled,
                headcountRequired,
                openSkillGaps,
                alerts,
                planStatus,
                workloadPerVolunteer
        );
    }

    private List<WorkloadDto> computeWorkload(UUID eventId, List<AssignmentDto> assignments) {
        if (assignments == null || assignments.isEmpty()) {
            return List.of();
        }

        Map<UUID, Task> tasksById = taskRepository.findByEventId(eventId).stream()
                .collect(Collectors.toMap(Task::getId, Function.identity()));

        Map<UUID, String> volunteerNames = new HashMap<>();
        Map<UUID, Long> secondsByVolunteer = new LinkedHashMap<>();

        for (AssignmentDto assignment : assignments) {
            UUID volunteerId = assignment.volunteerId();
            volunteerNames.putIfAbsent(volunteerId, assignment.volunteerName());

            Task task = tasksById.get(assignment.taskId());
            long seconds = 0L;
            if (task != null && task.getStartTime() != null && task.getEndTime() != null) {
                seconds = Math.max(0L, Duration.between(task.getStartTime(), task.getEndTime()).toSeconds());
            }
            secondsByVolunteer.merge(volunteerId, seconds, Long::sum);
        }

        List<WorkloadDto> result = new ArrayList<>(secondsByVolunteer.size());
        for (Map.Entry<UUID, Long> entry : secondsByVolunteer.entrySet()) {
            UUID volunteerId = entry.getKey();
            String name = volunteerNames.getOrDefault(volunteerId, "");
            double hours = BigDecimal.valueOf(entry.getValue())
                    .divide(BigDecimal.valueOf(3600), 1, RoundingMode.HALF_UP)
                    .doubleValue();
            result.add(new WorkloadDto(volunteerId, name, hours));
        }

        result.sort(Comparator
                .comparing(WorkloadDto::volunteerName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER.thenComparing(String::compareTo)))
                .thenComparing(WorkloadDto::volunteerId));

        return result;
    }
}

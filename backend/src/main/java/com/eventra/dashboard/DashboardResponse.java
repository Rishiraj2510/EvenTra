package com.eventra.dashboard;

import java.util.List;

public record DashboardResponse(
        long volunteersRegistered,
        long activeTasks,
        Long headcountFilled,
        Long headcountRequired,
        Long openSkillGaps,
        List<AlertDto> alerts,
        String planStatus,
        List<WorkloadDto> workloadPerVolunteer
) {
}

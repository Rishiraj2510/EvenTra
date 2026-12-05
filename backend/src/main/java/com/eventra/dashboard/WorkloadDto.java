package com.eventra.dashboard;

import java.util.UUID;

public record WorkloadDto(
        UUID volunteerId,
        String volunteerName,
        double hours
) {
}

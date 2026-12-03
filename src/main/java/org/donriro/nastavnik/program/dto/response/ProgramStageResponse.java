package org.donriro.nastavnik.program.dto.response;

import org.donriro.nastavnik.program.status.ProgramStageType;

import java.time.LocalDate;

public record ProgramStageResponse(
        Long id,
        ProgramStageType stageType,
        String title,
        String description,
        String directions,
        String mentorActivities,
        String menteeActivities,
        LocalDate startDate,
        LocalDate endDate,
        String expectedResults,
        Integer sortOrder
) {
}
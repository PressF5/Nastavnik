package org.donriro.nastavnik.program.dto.response;

import org.donriro.nastavnik.program.status.ProgramStageType;
import org.donriro.nastavnik.program.status.ProgramTaskStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record ProgramTaskResponse(
        Long id,
        Long programId,
        Long stageId,
        ProgramStageType stageType,
        String title,
        String direction,
        String description,
        String goal,
        String mentorActivity,
        String menteeActivity,
        LocalDate startDate,
        LocalDate dueDate,
        String expectedResult,
        String actualResult,
        String executionDescription,
        String reviewComment,
        ProgramTaskStatus status,
        Long createdById,
        String createdByName,
        Instant createdAt,
        Instant updatedAt,
        List<ProgramTaskDeficitResponse> deficits,
        List<ProgramTaskEventResponse> events
) {
}

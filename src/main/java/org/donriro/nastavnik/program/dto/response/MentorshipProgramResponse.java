package org.donriro.nastavnik.program.dto.response;

import org.donriro.nastavnik.program.status.ProgramCompletionType;
import org.donriro.nastavnik.program.status.ProgramStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record MentorshipProgramResponse(
        Long id,
        Long mentorshipId,
        String title,
        String goal,
        LocalDate startDate,
        LocalDate endDate,
        ProgramStatus status,
        String curatorName,
        Instant createdAt,
        Instant updatedAt,
        List<ProgramStageResponse> stages,
        ProgramCompletionType completionType,
        String completionReason,
        String finalConclusion,
        Instant completedAt
) {
}
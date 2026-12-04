package org.donriro.nastavnik.program.dto.response;

import org.donriro.nastavnik.program.status.ProfessionalDeficitStatus;

import java.time.Instant;

public record ProfessionalDeficitResponse(
        Long id,
        Long programId,
        String title,
        String description,
        String diagnosticResult,
        String targetResult,
        Integer priority,
        ProfessionalDeficitStatus status,
        Long createdById,
        String createdByName,
        Instant createdAt,
        Instant updatedAt
) {
}
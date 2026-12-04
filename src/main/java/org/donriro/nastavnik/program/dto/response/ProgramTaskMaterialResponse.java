package org.donriro.nastavnik.program.dto.response;

import org.donriro.nastavnik.program.status.ProgramTaskMaterialType;

import java.time.Instant;

public record ProgramTaskMaterialResponse(
        Long id,
        Long taskId,
        String title,
        String url,
        ProgramTaskMaterialType materialType,
        Long createdById,
        String createdByName,
        int sortOrder,
        Instant createdAt,
        Instant updatedAt
) {
}
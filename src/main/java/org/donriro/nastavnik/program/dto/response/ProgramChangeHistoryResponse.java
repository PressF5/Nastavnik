package org.donriro.nastavnik.program.dto.response;

import org.donriro.nastavnik.program.status.ProgramChangeAction;
import org.donriro.nastavnik.program.status.ProgramChangeEntityType;

import java.time.Instant;
import java.util.Map;

public record ProgramChangeHistoryResponse(
        Long id,
        ProgramChangeEntityType entityType,
        Long entityId,
        ProgramChangeAction action,
        Map<String, Object> oldValues,
        Map<String, Object> newValues,
        String changedBy,
        Instant createdAt
) {
}
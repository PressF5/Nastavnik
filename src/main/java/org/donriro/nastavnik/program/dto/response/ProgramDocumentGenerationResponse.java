package org.donriro.nastavnik.program.dto.response;

import java.time.Instant;

public record ProgramDocumentGenerationResponse(
        Long id,
        String generatedByName,
        Instant generatedAt
) {
}
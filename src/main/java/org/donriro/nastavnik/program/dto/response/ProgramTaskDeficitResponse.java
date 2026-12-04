package org.donriro.nastavnik.program.dto.response;

import org.donriro.nastavnik.program.status.ProfessionalDeficitStatus;

public record ProgramTaskDeficitResponse(
        Long deficitId,
        String title,
        Integer priority,
        ProfessionalDeficitStatus status
) {
}
package org.donriro.nastavnik.program.dto.response;

import org.donriro.nastavnik.program.status.ProgramApprovalDecision;
import org.donriro.nastavnik.program.status.ProgramApprovalSide;

import java.time.Instant;

public record ProgramApprovalResponse(
        Long id,
        Long programId,
        Long reviewerId,
        String reviewerName,
        ProgramApprovalSide reviewerSide,
        ProgramApprovalDecision decision,
        String comment,
        Instant createdAt
) {
}
package org.donriro.nastavnik.program.dto.response;

import org.donriro.nastavnik.program.status.ProfessionalDeficitReviewDecision;

import java.time.Instant;

public record ProfessionalDeficitReviewResponse(
        Long id,
        Long deficitId,
        ProfessionalDeficitReviewDecision decision,
        String comment,
        Long reviewerId,
        String reviewerName,
        Instant createdAt
) {
}
package org.donriro.nastavnik.program.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.donriro.nastavnik.program.status.ProfessionalDeficitReviewDecision;

public record ReviewProfessionalDeficitRequest(

        @NotNull(message = "Необходимо указать решение.")
        ProfessionalDeficitReviewDecision decision,

        @Size(max = 5000, message = "Комментарий не должен превышать 5000 символов.")
        String comment
) {
}
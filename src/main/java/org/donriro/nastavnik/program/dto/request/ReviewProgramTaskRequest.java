package org.donriro.nastavnik.program.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.donriro.nastavnik.program.status.ProgramTaskReviewDecision;

public record ReviewProgramTaskRequest(

        @NotNull(message = "Необходимо выбрать решение.")
        ProgramTaskReviewDecision decision,

        @Size(max = 5000, message = "Комментарий не должен превышать 5000 символов.")
        String comment

) {
}

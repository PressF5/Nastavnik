package org.donriro.nastavnik.program.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.donriro.nastavnik.program.status.ProgramCompletionType;

public record CompleteMentorshipProgramRequest(

        @NotNull(message = "Необходимо указать тип завершения ППН.")
        ProgramCompletionType completionType,

        @Size(max = 20000, message = "Итоговое заключение не должно превышать 20000 символов.")
        String finalConclusion,

        @Size(max = 10000, message = "Причина завершения не должна превышать 10000 символов.")
        String completionReason

) {
}
package org.donriro.nastavnik.program.dto.request;

import jakarta.validation.constraints.Size;

public record UpdateProgramEventRequest(

        @Size(max = 10000, message = "Результат участия не должен превышать 10000 символов.")
        String participationResult,

        @Size(max = 10000, message = "Примечание не должно превышать 10000 символов.")
        String notes

) {
}
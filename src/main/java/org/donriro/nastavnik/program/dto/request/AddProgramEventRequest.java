package org.donriro.nastavnik.program.dto.request;

import jakarta.validation.constraints.NotNull;

public record AddProgramEventRequest(

        @NotNull(message = "Необходимо выбрать мероприятие.")
        Long eventId

) {
}
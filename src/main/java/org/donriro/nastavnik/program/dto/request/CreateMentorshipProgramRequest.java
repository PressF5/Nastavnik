package org.donriro.nastavnik.program.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record CreateMentorshipProgramRequest(

        @NotBlank(message = "Название программы обязательно.")
        @Size(max = 300, message = "Название программы не должно превышать 300 символов.")
        String title,

        @NotBlank(message = "Цель программы обязательна.")
        String goal,

        @NotNull(message = "Дата начала программы обязательна.")
        LocalDate startDate,

        @NotNull(message = "Дата окончания программы обязательна.")
        LocalDate endDate

) {
}

package org.donriro.nastavnik.program.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public record UpdateMentorshipProgramRequest(

        @NotBlank(message = "Название программы обязательно.")
        @Size(max = 300, message = "Название программы не должно превышать 300 символов.")
        String title,

        @NotBlank(message = "Цель программы обязательна.")
        String goal,

        @NotNull(message = "Дата начала программы обязательна.")
        LocalDate startDate,

        @NotNull(message = "Дата окончания программы обязательна.")
        LocalDate endDate,

        @NotNull(message = "Необходимо передать этапы программы.")
        @Size(min = 3, max = 3, message = "Программа должна содержать ровно три этапа.")
        List<@Valid StageUpdate> stages

) {

    public record StageUpdate(

            @NotNull(message = "Необходимо указать идентификатор этапа.")
            Long id,

            @NotBlank(message = "Название этапа обязательно.")
            @Size(max = 300, message = "Название этапа не должно превышать 300 символов.")
            String title,

            String description,

            String directions,

            String mentorActivities,

            String menteeActivities,

            LocalDate startDate,

            LocalDate endDate,

            String expectedResults
    ) {
    }
}
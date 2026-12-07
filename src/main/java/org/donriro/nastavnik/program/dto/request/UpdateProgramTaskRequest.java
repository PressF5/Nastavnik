package org.donriro.nastavnik.program.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public record UpdateProgramTaskRequest(

        @NotNull(message = "Этап задачи обязателен.")
        Long stageId,

        @NotBlank(message = "Название задачи обязательно.")
        @Size(max = 300, message = "Название задачи не должно превышать 300 символов.")
        String title,

        String direction,

        String description,

        @NotBlank(message = "Цель задачи обязательна.")
        String goal,

        String mentorActivity,

        String menteeActivity,

        LocalDate startDate,

        @NotNull(message = "Срок выполнения задачи обязателен.")
        LocalDate dueDate,

        @NotBlank(message = "Ожидаемый результат обязателен.")
        String expectedResult,

        List<Long> deficitIds

) {
}
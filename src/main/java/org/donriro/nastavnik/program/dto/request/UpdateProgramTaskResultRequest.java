package org.donriro.nastavnik.program.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateProgramTaskResultRequest(

        @NotBlank(message = "Фактический результат обязателен.")
        @Size(max = 10000, message = "Описание результата слишком длинное.")
        String actualResult,

        @NotBlank(message = "Описание выполнения задачи обязательно.")
        @Size(max = 10000, message = "Описание выполнения слишком длинное.")
        String executionDescription
) {
}

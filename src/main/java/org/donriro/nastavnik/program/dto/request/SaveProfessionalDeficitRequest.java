package org.donriro.nastavnik.program.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SaveProfessionalDeficitRequest(

        @NotBlank(message = "Название профессионального дефицита обязательно.")
        @Size(max = 300, message = "Название не должно превышать 300 символов.")
        String title,

        @NotBlank(message = "Описание проблемы обязательно.")
        String description,

        @NotBlank(message = "Диагностический результат обязателен.")
        String diagnosticResult,

        @NotBlank(message = "Целевой результат обязателен.")
        String targetResult,

        Integer priority
) {
}
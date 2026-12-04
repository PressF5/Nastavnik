package org.donriro.nastavnik.program.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SaveProgramTaskMaterialRequest(

        @NotBlank(message = "Название материала обязательно.")
        @Size(max = 300, message = "Название не должно превышать 300 символов.")
        String title,

        @NotBlank(message = "Ссылка обязательна.")
        @Size(max = 2000, message = "Ссылка не должна превышать 2000 символов.")
        String url

) {
}
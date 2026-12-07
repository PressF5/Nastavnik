package org.donriro.nastavnik.program.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateProgramTaskCommentRequest(

        @NotBlank(message = "Комментарий не может быть пустым.")
        @Size(max = 10000, message = "Комментарий не должен превышать 10000 символов.")
        String content

) {
}
package org.donriro.nastavnik.user.profile.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangeInitialPasswordRequest(
        @NotBlank
        @Size(min = 8, max = 100)
        String newPassword,

        @NotBlank
        @Size(min = 8, max = 100)
        String confirmPassword
) {
}

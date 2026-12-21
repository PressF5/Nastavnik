package org.donriro.nastavnik.user.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.donriro.nastavnik.user.role.RoleCode;

public record PasswordResetRequest(
        @NotBlank @Email @Size(max = 250) String email,
        @NotBlank @Size(max = 100) String firstName,
        @NotBlank @Size(max = 100) String lastName,
        @Size(max = 100) String middleName,
        RoleCode role
) {}
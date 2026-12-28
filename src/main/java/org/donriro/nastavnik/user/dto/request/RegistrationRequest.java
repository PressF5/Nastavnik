package org.donriro.nastavnik.user.dto.request;

import jakarta.validation.constraints.*;
import org.donriro.nastavnik.user.role.RoleCode;
import org.donriro.nastavnik.user.validation.ValidRegistration;

import java.time.LocalDate;

@ValidRegistration
public record RegistrationRequest(

        @NotBlank
        @Size(max = 100)
        String firstName,

        @NotBlank
        @Size(max = 100)
        String lastName,

        @Size(max = 100)
        String middleName,

        @NotBlank
        @Email
        @Size(max = 250)
        String email,

        @NotBlank
        @Size(min = 8, max = 100)
        String password,

        @NotNull
        LocalDate birthDate,

        @NotNull
        RoleCode role,

        @Size(max = 150)
        String position,

        @Positive
        Long msuId,

        @Positive
        Long educationalOrganizationId,

        @NotNull
        @AssertTrue(message = "Для регистрации необходимо принять согласие на обработку персональных данных.")
        Boolean personalDataConsentAccepted
) {
}
package org.donriro.nastavnik.organization.educationalorganization.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateEducationalOrganizationRequest(

        @NotBlank
        @Size(max = 500)
        String name
) {
}
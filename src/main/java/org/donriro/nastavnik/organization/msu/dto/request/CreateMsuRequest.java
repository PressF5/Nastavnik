package org.donriro.nastavnik.organization.msu.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateMsuRequest(

        @NotBlank
        @Size(max = 500)
        String name
) {
}
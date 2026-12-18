package org.donriro.nastavnik.organization.educationalorganization.dto.response;

public record EducationalOrganizationResponse(
        Long id,
        String name,
        Long msuId,
        String msuName
) {
}
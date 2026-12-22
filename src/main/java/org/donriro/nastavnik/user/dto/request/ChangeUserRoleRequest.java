package org.donriro.nastavnik.user.dto.request;

import org.donriro.nastavnik.user.role.RoleCode;

public record ChangeUserRoleRequest(
        RoleCode role,
        Long msuId,
        Long educationalOrganizationId
) {
}

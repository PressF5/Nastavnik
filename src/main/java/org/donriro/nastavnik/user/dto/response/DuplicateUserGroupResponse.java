package org.donriro.nastavnik.user.dto.response;

import java.util.List;

public record DuplicateUserGroupResponse(
        String name,
        List<RegistrationResponse> users,
        boolean highConfidence
) {
}

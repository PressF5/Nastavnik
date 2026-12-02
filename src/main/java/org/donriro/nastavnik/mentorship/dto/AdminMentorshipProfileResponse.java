package org.donriro.nastavnik.mentorship.dto;

import org.donriro.nastavnik.mentorship.status.MentorshipStatus;
import org.donriro.nastavnik.user.role.RoleCode;

import java.time.Instant;

public record AdminMentorshipProfileResponse(
        Long mentorshipId,
        Long academicYearId,
        String academicYearName,
        MentorshipStatus status,
        Instant createdAt,
        Instant startedAt,
        Instant endedAt,

        Long relatedUserId,
        String relatedUserFirstName,
        String relatedUserLastName,
        String relatedUserMiddleName,
        RoleCode relatedUserRole,
        String relatedUserEducationalOrganizationName
) {
}

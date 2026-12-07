package org.donriro.nastavnik.program.dto.response;

import org.donriro.nastavnik.user.role.RoleCode;

import java.time.Instant;

public record ProgramTaskCommentResponse(
        Long id,
        Long taskId,
        Long authorId,
        String authorName,
        RoleCode authorRole,
        String content,
        Instant createdAt
) {
}
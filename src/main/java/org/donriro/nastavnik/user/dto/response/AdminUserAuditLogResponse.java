
package org.donriro.nastavnik.user.dto.response;

import org.donriro.nastavnik.user.entity.UserAuditLog;
import org.donriro.nastavnik.user.role.RoleCode;
import org.donriro.nastavnik.user.status.AccountStatus;
import org.donriro.nastavnik.user.status.AuditSource;

import java.time.Instant;

public record AdminUserAuditLogResponse(
        Long id,
        String action,
        Instant createdAt,
        Long actorId,
        String actorFirstName,
        String actorLastName,
        String actorMiddleName,
        RoleCode actorRole,
        AccountStatus oldAccountStatus,
        AccountStatus newAccountStatus,
        Boolean oldIsBlocked,
        Boolean newIsBlocked,
        String comment,
        AuditSource source
) {

    public static AdminUserAuditLogResponse from(UserAuditLog auditLog) {
        var actor = auditLog.getActor();

        return new AdminUserAuditLogResponse(
                auditLog.getId(),
                auditLog.getAction(),
                auditLog.getCreatedAt(),
                actor != null ? actor.getId() : null,
                actor != null ? actor.getFirstName() : null,
                actor != null ? actor.getLastName() : null,
                actor != null ? actor.getMiddleName() : null,
                actor != null && actor.getRole() != null
                        ? actor.getRole().getCode()
                        : null,
                auditLog.getOldAccountStatus(),
                auditLog.getNewAccountStatus(),
                auditLog.getOldIsBlocked(),
                auditLog.getNewIsBlocked(),
                auditLog.getComment(),
                auditLog.getSource()
        );
    }
}

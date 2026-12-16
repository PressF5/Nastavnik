package org.donriro.nastavnik.user.repository;

import org.donriro.nastavnik.user.entity.UserAuditLog;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface UserAuditLogRepository extends JpaRepository<UserAuditLog, Long> {

    @EntityGraph(attributePaths = {"actor", "actor.role"})
    List<UserAuditLog> findAllByUser_IdOrderByCreatedAtDescIdDesc(Long userId);
}

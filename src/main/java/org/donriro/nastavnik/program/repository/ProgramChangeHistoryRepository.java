package org.donriro.nastavnik.program.repository;

import org.donriro.nastavnik.program.entity.ProgramChangeHistory;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ProgramChangeHistoryRepository extends JpaRepository<ProgramChangeHistory, Long> {

    /**
     * Возвращает историю ППН от новых записей к старым.
     * Данные автора загружаются сразу, чтобы избежать дополнительных запросов.
     */
    @EntityGraph(attributePaths = "changedBy")
    List<ProgramChangeHistory> findAllByProgram_IdOrderByCreatedAtDesc(Long programId);
}
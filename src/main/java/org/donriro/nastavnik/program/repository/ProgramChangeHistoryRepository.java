package org.donriro.nastavnik.program.repository;

import org.donriro.nastavnik.program.entity.ProgramChangeHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ProgramChangeHistoryRepository extends JpaRepository<ProgramChangeHistory, Long> {
}
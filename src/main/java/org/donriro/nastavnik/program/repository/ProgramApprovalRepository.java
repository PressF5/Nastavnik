package org.donriro.nastavnik.program.repository;

import org.donriro.nastavnik.program.entity.ProgramApproval;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ProgramApprovalRepository extends JpaRepository<ProgramApproval, Long> {

    /**
     * Возвращает все решения по согласованию ППН в хронологическом порядке.
     */
    List<ProgramApproval> findAllByProgram_IdOrderByCreatedAtAsc(Long programId);
}
package org.donriro.nastavnik.program.repository;

import org.donriro.nastavnik.program.entity.ProgramStage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ProgramStageRepository extends JpaRepository<ProgramStage, Long> {
    List<ProgramStage> findAllByProgram_IdOrderBySortOrderAsc(Long programId);
}
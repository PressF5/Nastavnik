package org.donriro.nastavnik.program.repository;

import org.donriro.nastavnik.program.entity.ProgramDocumentGeneration;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ProgramDocumentGenerationRepository extends JpaRepository<ProgramDocumentGeneration, Long> {

    /**
     * Возвращает историю генерации документов конкретной ППН.
     */
    @EntityGraph(attributePaths = "generatedBy")
    List<ProgramDocumentGeneration> findAllByProgram_IdOrderByGeneratedAtDesc(Long programId);
}
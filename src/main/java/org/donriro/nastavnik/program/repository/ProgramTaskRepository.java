
package org.donriro.nastavnik.program.repository;

import jakarta.persistence.LockModeType;
import org.donriro.nastavnik.program.entity.ProgramTask;
import org.donriro.nastavnik.program.status.ProgramTaskStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProgramTaskRepository extends JpaRepository<ProgramTask, Long> {

    /**
     * Возвращает все задачи ППН в порядке этапов и сроков выполнения.
     */
    @EntityGraph(attributePaths = {
            "stage",
            "createdBy",
            "deficitLinks",
            "deficitLinks.deficit",
    })
    List<ProgramTask> findAllByProgram_IdOrderByStage_SortOrderAscDueDateAsc(Long programId);

    /**
     * Возвращает задачи конкретного этапа.
     */
    @EntityGraph(attributePaths = {
            "stage",
            "createdBy",
            "deficitLinks",
            "deficitLinks.deficit",
    })
    List<ProgramTask> findAllByProgram_IdAndStage_IdOrderByDueDateAscCreatedAtAsc(Long programId, Long stageId);

    /**
     * Находит задачу в рамках конкретной ППН.
     */
    @EntityGraph(attributePaths = {
            "stage",
            "createdBy",
            "deficitLinks",
            "deficitLinks.deficit",
    })
    Optional<ProgramTask> findByIdAndProgram_Id(Long taskId, Long programId);

    /**
     * Находит задачу в указанной ППН и блокирует её на время изменения.
     */
    @EntityGraph(attributePaths = {
            "stage",
            "createdBy",
            "deficitLinks",
            "deficitLinks.deficit",
    })
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
    SELECT t
    FROM ProgramTask t
    WHERE t.id = :taskId
      AND t.program.id = :programId
    """)
    Optional<ProgramTask> findByIdAndProgramIdForUpdate(@Param("programId") Long programId, @Param("taskId") Long taskId);

    /**
     * Проверяет наличие задач в ППН.
     */
    boolean existsByProgram_Id(Long programId);

    /**
     * Возвращает количество всех задач ППН.
     */
    long countByProgram_Id(Long programId);

    /**
     * Возвращает количество задач ППН с указанным статусом.
     */
    long countByProgram_IdAndStatus(Long programId, ProgramTaskStatus status);
}

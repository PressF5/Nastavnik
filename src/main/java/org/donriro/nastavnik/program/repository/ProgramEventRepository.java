package org.donriro.nastavnik.program.repository;

import jakarta.persistence.LockModeType;
import org.donriro.nastavnik.program.entity.ProgramEvent;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProgramEventRepository extends JpaRepository<ProgramEvent, Long> {

    @EntityGraph(attributePaths = {
            "event",
            "event.speakers",
            "event.materialLinks",
            "event.academicYear",
            "event.region",
            "event.msu"
    })
    List<ProgramEvent> findAllByProgram_IdOrderByEvent_StartAtAsc(Long programId);

    @EntityGraph(attributePaths = {
            "event",
            "event.speakers",
            "event.materialLinks",
            "event.academicYear",
            "event.region",
            "event.msu"
    })
    Optional<ProgramEvent> findByIdAndProgram_Id(Long id, Long programId);

    @EntityGraph(attributePaths = {
            "event",
            "event.speakers",
            "event.materialLinks",
            "event.academicYear",
            "event.region",
            "event.msu"
    })
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT pe
            FROM ProgramEvent pe
            WHERE pe.id = :id
              AND pe.program.id = :programId
            """)
    Optional<ProgramEvent> findByIdAndProgramIdForUpdate(@Param("id") Long id, @Param("programId") Long programId);

    boolean existsByProgram_IdAndEvent_Id(Long programId, Long eventId);

    @Query("""
            SELECT pe.event.id
            FROM ProgramEvent pe
            WHERE pe.program.id = :programId
            """)
    List<Long> findEventIdsByProgramId(@Param("programId") Long programId);

    boolean existsByProgram_Id(Long programId);
}
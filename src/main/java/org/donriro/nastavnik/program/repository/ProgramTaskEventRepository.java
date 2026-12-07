package org.donriro.nastavnik.program.repository;

import org.donriro.nastavnik.program.entity.ProgramTaskEvent;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ProgramTaskEventRepository extends JpaRepository<ProgramTaskEvent, Long> {

    Optional<ProgramTaskEvent> findByTask_IdAndProgramEvent_Id(Long taskId, Long programEventId);

    boolean existsByProgramEvent_Id(Long programEventId);

    /**
     * Пакетно загружает мероприятия, привязанные к указанным задачам.
     *
     * Загружаются только связи ManyToOne, без дополнительных List-коллекций.
     */
    @EntityGraph(attributePaths = {
            "task",
            "programEvent",
            "programEvent.program",
            "programEvent.event",
            "programEvent.event.academicYear"
    })
    List<ProgramTaskEvent> findAllByTask_IdIn(Collection<Long> taskIds);
}
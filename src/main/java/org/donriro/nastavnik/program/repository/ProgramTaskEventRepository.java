package org.donriro.nastavnik.program.repository;

import org.donriro.nastavnik.program.entity.ProgramTaskEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ProgramTaskEventRepository extends JpaRepository<ProgramTaskEvent, Long> {

    Optional<ProgramTaskEvent> findByTask_IdAndProgramEvent_Id(Long taskId, Long programEventId);

    boolean existsByProgramEvent_Id(Long programEventId);
}
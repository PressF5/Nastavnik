package org.donriro.nastavnik.program.repository;

import org.donriro.nastavnik.program.entity.ProgramTaskComment;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ProgramTaskCommentRepository extends JpaRepository<ProgramTaskComment, Long> {

    /**
     * Возвращает комментарии задачи в хронологическом порядке.
     */
    @EntityGraph(attributePaths = "author")
    List<ProgramTaskComment> findAllByTask_IdOrderByCreatedAtAsc(Long taskId);
}
package org.donriro.nastavnik.program.repository;

import org.donriro.nastavnik.program.entity.ProgramTaskMaterial;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ProgramTaskMaterialRepository extends JpaRepository<ProgramTaskMaterial, Long> {

    @EntityGraph(attributePaths = "createdBy")
    List<ProgramTaskMaterial> findAllByTask_IdOrderBySortOrderAscIdAsc(Long taskId);

    @EntityGraph(attributePaths = "createdBy")
    Optional<ProgramTaskMaterial> findByIdAndTask_Id(Long id, Long taskId);

    int countByTask_Id(Long taskId);

    @EntityGraph(attributePaths = "createdBy")
    List<ProgramTaskMaterial> findAllByTask_IdInOrderByTask_IdAscSortOrderAscIdAsc(Collection<Long> taskIds);
}
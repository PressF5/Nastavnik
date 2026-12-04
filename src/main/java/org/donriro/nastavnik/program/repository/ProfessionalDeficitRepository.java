package org.donriro.nastavnik.program.repository;

import org.donriro.nastavnik.program.entity.ProfessionalDeficit;
import org.donriro.nastavnik.program.status.ProfessionalDeficitStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ProfessionalDeficitRepository extends JpaRepository<ProfessionalDeficit, Long> {

    @EntityGraph(attributePaths = "createdBy")
    List<ProfessionalDeficit> findAllByProgram_IdOrderByCreatedAtAsc(Long programId);

    @EntityGraph(attributePaths = "createdBy")
    Optional<ProfessionalDeficit> findByIdAndProgram_Id(Long id, Long programId);

    boolean existsByProgram_IdAndStatusIn(Long programId, Collection<ProfessionalDeficitStatus> statuses);

    @EntityGraph(attributePaths = "createdBy")
    List<ProfessionalDeficit> findAllByIdInAndProgram_IdAndStatus(Collection<Long> ids, Long programId, ProfessionalDeficitStatus status);
}
package org.donriro.nastavnik.program.repository;

import org.donriro.nastavnik.program.entity.ProgramApproval;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ProgramApprovalRepository extends JpaRepository<ProgramApproval, Long> {
}
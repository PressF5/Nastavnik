package org.donriro.nastavnik.program.repository;

import org.donriro.nastavnik.program.entity.MentorshipProgram;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface MentorshipProgramRepository extends JpaRepository<MentorshipProgram, Long> {
    boolean existsByMentorship_Id(Long mentorshipId);
    Optional<MentorshipProgram> findByMentorship_Id(Long mentorshipId);
}
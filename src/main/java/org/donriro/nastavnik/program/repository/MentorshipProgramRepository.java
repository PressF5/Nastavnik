package org.donriro.nastavnik.program.repository;

import jakarta.persistence.LockModeType;
import org.donriro.nastavnik.program.entity.MentorshipProgram;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface MentorshipProgramRepository extends JpaRepository<MentorshipProgram, Long> {
    boolean existsByMentorship_Id(Long mentorshipId);
    Optional<MentorshipProgram> findByMentorship_Id(Long mentorshipId);
    /**
     * Находит ППН и блокирует её на время изменения статуса
     * и сохранения решения участника.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT p
        FROM MentorshipProgram p
        WHERE p.id = :programId
    """)
    Optional<MentorshipProgram> findByIdForUpdate(@Param("programId") Long programId);
}
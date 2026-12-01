package org.donriro.nastavnik.event.repository;

import org.donriro.nastavnik.event.entity.Event;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Set;

@Repository
public interface EventRepository extends JpaRepository<Event, Long>, JpaSpecificationExecutor<Event> {
    boolean existsByAcademicYear_IdAndActiveTrueAndEndAtAfter(Long academicYearId, LocalDateTime dateTime);
    boolean existsByAcademicYear_Id(Long academicYearId);
    @Query("""
        SELECT DISTINCT e.academicYear.id
        FROM Event e
        WHERE e.academicYear.id IN :academicYearIds
    """)
    Set<Long> findAcademicYearIdsWithEvents(@Param("academicYearIds") Set<Long> academicYearIds);
}

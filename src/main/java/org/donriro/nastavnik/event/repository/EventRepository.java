package org.donriro.nastavnik.event.repository;

import org.donriro.nastavnik.event.entity.Event;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;

@Repository
public interface EventRepository extends JpaRepository<Event, Long>, JpaSpecificationExecutor<Event> {
    boolean existsByAcademicYear_IdAndActiveTrueAndEndAtAfter(Long academicYearId, LocalDateTime dateTime);
    boolean existsByAcademicYear_Id(Long academicYearId);
}

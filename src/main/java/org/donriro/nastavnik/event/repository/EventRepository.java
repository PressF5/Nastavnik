package org.donriro.nastavnik.event.repository;

import org.donriro.nastavnik.event.entity.Event;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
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

    /**
     * Возвращает активные мероприятия региона:
     * федеральные и региональные — для всего региона;
     * муниципальные — только для указанного МСУ.
     */
    @EntityGraph(attributePaths = {
            "speakers",
            "materialLinks",
            "academicYear",
            "region",
            "msu"
    })
    @Query("""
        SELECT e
        FROM Event e
        WHERE e.region.id = :regionId
          AND e.academicYear.id = :academicYearId
          AND e.active = true
          AND (
              e.level IN (
                  org.donriro.nastavnik.event.status.EventLevel.FEDERAL,
                  org.donriro.nastavnik.event.status.EventLevel.REGIONAL
              )
              OR (
                  e.level = org.donriro.nastavnik.event.status.EventLevel.MUNICIPAL
                  AND e.msu.id = :msuId
              )
          )
        ORDER BY e.startAt ASC
        """)
    List<Event> findAvailableForMentorship(@Param("regionId") Long regionId, @Param("msuId") Long msuId, @Param("academicYearId") Long academicYearId);
}

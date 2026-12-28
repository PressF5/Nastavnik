package org.donriro.nastavnik.mentorship.repository;

import jakarta.persistence.LockModeType;
import org.donriro.nastavnik.mentorship.entity.Mentorship;
import org.donriro.nastavnik.mentorship.status.MentorshipStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.Set;

@Repository
public interface MentorshipRepository extends JpaRepository<Mentorship, Long> {

    // Заявки, адресованные конкретному наставнику.
    List<Mentorship> findAllByMentor_IdAndStatusOrderByCreatedAtDesc(Long mentorId, MentorshipStatus status);

    // Действующие наставляемые конкретного наставника.
    List<Mentorship> findAllByMentor_IdAndStatusOrderByStartedAtDesc(Long mentorId, MentorshipStatus status);

    // Проверяем, есть ли у наставляемого ожидающая или действующая связь.
    boolean existsByMentee_IdAndStatusIn(Long menteeId, List<MentorshipStatus> statuses);

    // Проверяем, есть ли у наставника действующая связь с наставляемым.
    boolean existsByMentor_IdAndMentee_IdAndAcademicYear_IdAndStatus(Long mentorId, Long menteeId, Long academicYearId, MentorshipStatus status);
    long countByMentor_IdAndStatus(Long mentorId, MentorshipStatus status);
    Optional<Mentorship> findByIdAndMentor_Id(Long mentorshipId, Long mentorId);

    /**
     * Назначения наставничества наставляемых конкретной ОО.
     * Поиск выполняется по ФИО наставника и наставляемого.
     * Статус необязательный: если не передан, возвращаются все назначения.
     */
    @Query(
            value = """
                SELECT m
                FROM Mentorship m
                JOIN m.mentee mentee
                JOIN m.mentor mentor
                WHERE mentee.educationalOrganization.id = :organizationId
                  AND (:status IS NULL OR m.status = :status)
                  AND m.academicYear.id = :academicYearId
                  AND (
                      :search = ''
                      OR LOWER(
                          CONCAT(
                              CONCAT(
                                  CONCAT(COALESCE(mentee.lastName, ''), ' '),
                                  COALESCE(mentee.firstName, '')
                              ),
                              CONCAT(' ', COALESCE(mentee.middleName, ''))
                          )
                      ) LIKE LOWER(CONCAT('%', :search, '%'))
                      OR LOWER(
                          CONCAT(
                              CONCAT(
                                  CONCAT(COALESCE(mentor.lastName, ''), ' '),
                                  COALESCE(mentor.firstName, '')
                              ),
                              CONCAT(' ', COALESCE(mentor.middleName, ''))
                          )
                      ) LIKE LOWER(CONCAT('%', :search, '%'))
                  )
                """,
            countQuery = """
                SELECT COUNT(m)
                FROM Mentorship m
                JOIN m.mentee mentee
                JOIN m.mentor mentor
                WHERE mentee.educationalOrganization.id = :organizationId
                  AND (:status IS NULL OR m.status = :status)
                  AND m.academicYear.id = :academicYearId
                  AND (
                      :search = ''
                      OR LOWER(
                          CONCAT(
                              CONCAT(
                                  CONCAT(COALESCE(mentee.lastName, ''), ' '),
                                  COALESCE(mentee.firstName, '')
                              ),
                              CONCAT(' ', COALESCE(mentee.middleName, ''))
                          )
                      ) LIKE LOWER(CONCAT('%', :search, '%'))
                      OR LOWER(
                          CONCAT(
                              CONCAT(
                                  CONCAT(COALESCE(mentor.lastName, ''), ' '),
                                  COALESCE(mentor.firstName, '')
                              ),
                              CONCAT(' ', COALESCE(mentor.middleName, ''))
                          )
                      ) LIKE LOWER(CONCAT('%', :search, '%'))
                  )
                """
    )
    Page<Mentorship> findAllForOrganization(
            @Param("organizationId") Long organizationId,
            @Param("academicYearId") Long academicYearId,
            @Param("status") MentorshipStatus status,
            @Param("search") String search,
            Pageable pageable);

    // Текущее назначение наставляемого: ожидающее или действующее.
    Optional<Mentorship> findFirstByMentee_IdAndStatusInOrderByCreatedAtDesc(Long menteeId, List<MentorshipStatus> statuses);

    // Подсчитывает действующих наставляемых наставника в конкретном учебном году.
    long countByMentor_IdAndAcademicYear_IdAndStatus(Long mentorId, Long academicYearId, MentorshipStatus status);

    // Проверяет наличие ожидающей или действующей пары наставляемого в конкретном году.
    boolean existsByMentee_IdAndAcademicYear_IdAndStatusIn(Long menteeId, Long academicYearId, List<MentorshipStatus> statuses);

    // Возвращает заявки наставника за конкретный учебный год.
    List<Mentorship> findAllByMentor_IdAndAcademicYear_IdAndStatusOrderByCreatedAtDesc(Long mentorId, Long academicYearId, MentorshipStatus status);

    // Возвращает действующие пары наставника за конкретный учебный год.
    List<Mentorship> findAllByMentor_IdAndAcademicYear_IdAndStatusOrderByStartedAtDesc(Long mentorId, Long academicYearId, MentorshipStatus status);

    // Находит ожидающую или действующую пару наставляемого в конкретном году.
    Optional<Mentorship> findFirstByMentee_IdAndAcademicYear_IdAndStatusInOrderByCreatedAtDesc(Long menteeId, Long academicYearId, List<MentorshipStatus> statuses);

    /**
     * Находит действующую пару наставника и наставляемого
     * в конкретном учебном году.
     */
    Optional<Mentorship> findFirstByMentor_IdAndMentee_IdAndAcademicYear_IdAndStatusOrderByStartedAtDesc(
            Long mentorId,
            Long menteeId,
            Long academicYearId,
            MentorshipStatus status
    );

    // Возвращает действующие и завершённые пары наставника за конкретный год.
    List<Mentorship> findAllByMentor_IdAndAcademicYear_IdAndStatusInOrderByStartedAtDesc(
            Long mentorId,
            Long academicYearId,
            List<MentorshipStatus> statuses
    );

    // Находит пару наставника и наставляемого с указанными статусами за конкретный год.
    Optional<Mentorship> findFirstByMentor_IdAndMentee_IdAndAcademicYear_IdAndStatusInOrderByStartedAtDesc(
            Long mentorId,
            Long menteeId,
            Long academicYearId,
            List<MentorshipStatus> statuses
    );

    /**
     * Проверяет, существуют ли наставнические пары, связанные с учебным годом.
     * Учитываются все статусы, в том числе PENDING и REJECTED.
     */
    boolean existsByAcademicYear_Id(Long academicYearId);

    /**
     * Возвращает ID учебных годов, к которым привязаны наставнические пары.
     */
    @Query("""
    select distinct mentorship.academicYear.id
    from Mentorship mentorship
    where mentorship.academicYear.id in :academicYearIds
    """)
    Set<Long> findAcademicYearIdsWithMentorships(@Param("academicYearIds") Set<Long> academicYearIds);

    /**
     * Возвращает всю историю наставничества конкретного наставника.
     * Сначала идут более новые учебные годы.
     */
    @Query("""
        SELECT m
        FROM Mentorship m
        JOIN FETCH m.academicYear
        WHERE m.mentor.id = :mentorId
        ORDER BY m.academicYear.startDate DESC, m.createdAt DESC
        """)
    List<Mentorship> findAllHistoryByMentorId(@Param("mentorId") Long mentorId);

    /**
     * Возвращает всю историю наставничества конкретного наставляемого.
     * Сначала идут более новые учебные годы.
     */
    @Query("""
        SELECT m
        FROM Mentorship m
        JOIN FETCH m.academicYear
        WHERE m.mentee.id = :menteeId
        ORDER BY m.academicYear.startDate DESC, m.createdAt DESC
        """)
    List<Mentorship> findAllHistoryByMenteeId(@Param("menteeId") Long menteeId);

    /**
     * История связей пользователя для регионального администратора.
     * Область ограничивается регионом наставляемого.
     */
    @Query("""
        SELECT m
        FROM Mentorship m
        JOIN FETCH m.academicYear
        JOIN FETCH m.mentor mentor
        LEFT JOIN FETCH mentor.educationalOrganization
        JOIN FETCH m.mentee mentee
        LEFT JOIN FETCH mentee.educationalOrganization
        WHERE (m.mentor.id = :userId OR m.mentee.id = :userId)
          AND mentee.region.id = :regionId
        ORDER BY m.academicYear.startDate DESC, m.createdAt DESC
        """)
    List<Mentorship> findAllForRegionAdminProfile(@Param("userId") Long userId, @Param("regionId") Long regionId);

    /**
     * История связей пользователя для администратора МСУ.
     */
    @Query("""
        SELECT m
        FROM Mentorship m
        JOIN FETCH m.academicYear
        JOIN FETCH m.mentor mentor
        LEFT JOIN FETCH mentor.educationalOrganization
        JOIN FETCH m.mentee mentee
        LEFT JOIN FETCH mentee.educationalOrganization
        WHERE (m.mentor.id = :userId OR m.mentee.id = :userId)
          AND m.msu.id = :msuId
        ORDER BY m.academicYear.startDate DESC, m.createdAt DESC
        """)
    List<Mentorship> findAllForMsuAdminProfile(@Param("userId") Long userId, @Param("msuId") Long msuId);

    /**
     * История связей пользователя для администратора ОО.
     * Показываем только пары, в которых наставляемый относится к его ОО.
     */
    @Query("""
        SELECT m
        FROM Mentorship m
        JOIN FETCH m.academicYear
        JOIN FETCH m.mentor mentor
        LEFT JOIN FETCH mentor.educationalOrganization
        JOIN FETCH m.mentee mentee
        LEFT JOIN FETCH mentee.educationalOrganization
        WHERE (m.mentor.id = :userId OR m.mentee.id = :userId)
          AND mentee.educationalOrganization.id = :organizationId
        ORDER BY m.academicYear.startDate DESC, m.createdAt DESC
        """)
    List<Mentorship> findAllForOrganizationAdminProfile(@Param("userId") Long userId, @Param("organizationId") Long organizationId);

    /**
     * Проверяет, связан ли наставник с наставляемым из указанной ОО.
     */
    boolean existsByMentor_IdAndMentee_EducationalOrganization_Id(Long mentorId, Long organizationId);

    /**
     * Проверяет наличие любой наставнической пары пользователя.
     * Учитываются все статусы, чтобы не потерять историю наставничества и ИПН.
     */
    @Query("""
        SELECT CASE WHEN COUNT(m) > 0 THEN true ELSE false END
        FROM Mentorship m
        WHERE m.mentor.id = :userId OR m.mentee.id = :userId
        """)
    boolean existsAnyByUserId(@Param("userId") Long userId);

    /**
     * Находит назначение наставничества и блокирует его
     * на время создания ППН.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT m
        FROM Mentorship m
        WHERE m.id = :mentorshipId
          AND m.mentor.id = :mentorId
        """)
    Optional<Mentorship> findByIdAndMentor_IdForUpdate(
            @Param("mentorshipId") Long mentorshipId,
            @Param("mentorId") Long mentorId
    );

    /**
     * Актуальные наставнические связи региона для выгрузок.
     * Учитываются ожидающие и действующие пары.
     */
    @Query("""
        SELECT DISTINCT m
        FROM Mentorship m
        JOIN FETCH m.mentor mentor
        LEFT JOIN FETCH mentor.msu mentorMsu
        LEFT JOIN FETCH mentor.educationalOrganization mentorOrg
        LEFT JOIN FETCH mentorOrg.msu
        JOIN FETCH m.mentee mentee
        LEFT JOIN FETCH mentee.msu menteeMsu
        LEFT JOIN FETCH mentee.educationalOrganization menteeOrg
        LEFT JOIN FETCH menteeOrg.msu
        JOIN FETCH m.msu msu
        JOIN FETCH msu.region region
        WHERE region.id = :regionId
          AND m.status IN :statuses
        ORDER BY m.createdAt DESC
        """)
    List<Mentorship> findAllForRegionStatistics(
            @Param("regionId") Long regionId,
            @Param("statuses") List<MentorshipStatus> statuses
    );
}

package org.donriro.nastavnik.user.repository;

import jakarta.persistence.LockModeType;
import org.donriro.nastavnik.mentorship.status.MentorshipStatus;
import org.donriro.nastavnik.user.entity.User;
import org.donriro.nastavnik.user.role.RoleCode;
import org.donriro.nastavnik.user.status.AccountStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {

    boolean existsByEmail(String email);
    boolean existsByRoleCode(RoleCode roleCode);
    boolean existsByRoleCodeAndMsuId(RoleCode roleCode, Long msuId);
    boolean existsByEducationalOrganizationId(Long educationalOrganizationId);
    boolean existsByRoleCodeAndMsuIdAndAccountStatusIn(RoleCode roleCode, Long id, List<AccountStatus> activeAdminStatuses);
    boolean existsByRoleCodeAndEducationalOrganizationIdAndAccountStatusIn(RoleCode roleCode, Long educationalOrganizationId, List<AccountStatus> statuses);
    List<User> findAllByAccountStatus(AccountStatus status);

    @Query("""
        select u
        from User u
        join fetch u.role
        join fetch u.region
        left join fetch u.msu
        left join fetch u.educationalOrganization
        where u.email = :email
        """)
    Optional<User> findByEmailWithSecurityData(@Param("email") String email);

    /**
     * Возвращает подтверждённых и незаблокированных наставников
     * указанного МСУ, у которых есть свободные места.
     *
     * Наставники с тремя действующими наставляемыми исключаются.
     * Ожидающие заявки в лимит не входят.
     */
    @Query("""
            select u
            from User u
            join fetch u.role
            join fetch u.region
            left join fetch u.msu
            left join fetch u.educationalOrganization
            where u.role.code = :roleCode
              and u.msu.id = :msuId
              and u.accountStatus = :status
              and u.blocked = false
              and exists (
                  select mp.id
                  from MentorParticipation mp
                  where mp.mentor.id = u.id
                    and mp.academicYear.id = :academicYearId
                    and mp.participated = true
              )
              and (
                  select count(m.id)
                  from Mentorship m
                  where m.mentor.id = u.id
                    and m.academicYear.id = :academicYearId
                    and m.status = :mentorshipStatus
              ) < 3
              order by u.lastName, u.firstName, u.middleName
            """)
    List<User> findEligibleMentors(@Param("roleCode") RoleCode roleCode,
                                   @Param("msuId") Long msuId,
                                   @Param("status") AccountStatus status,
                                   @Param("mentorshipStatus") MentorshipStatus mentorshipStatus,
                                   @Param("academicYearId") Long academicYearId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select u
            from User u
            where u.id = :id
            """)
    Optional<User> findByIdForUpdate(@Param("id") Long id);
    /**
     * Возвращает наставляемых, которым можно назначить наставника.
     * Исключаются пользователи:
     * - с ожидающей заявкой PENDING;
     * - с действующим наставничеством ACCEPTED;
     * - не соответствующие возрастному ограничению.
     * Учитываются только подтверждённые и незаблокированные
     * аккаунты из указанной образовательной организации.
     */
    @Query("""
            select u
            from User u
            join fetch u.role
            left join fetch u.msu
            left join fetch u.educationalOrganization
            where u.role.code = :roleCode
              and u.educationalOrganization.id = :organizationId
              and u.accountStatus = :accountStatus
              and u.blocked = false
              and u.birthDate <= :today
              and u.birthDate > :oldestAllowedBirthDateExclusive
              and not exists (
                  select m.id
                  from Mentorship m
                  where m.mentee.id = u.id
                    and m.academicYear.id = :academicYearId
                    and m.status in :excludedStatuses
              )
            order by u.lastName, u.firstName, u.middleName
            """)
    List<User> findAvailableMentees(
            @Param("roleCode") RoleCode roleCode,
            @Param("organizationId") Long organizationId,
            @Param("accountStatus") AccountStatus accountStatus,
            @Param("excludedStatuses") List<MentorshipStatus> excludedStatuses,
            @Param("today") LocalDate today,
            @Param("oldestAllowedBirthDateExclusive") LocalDate oldestAllowedBirthDateExclusive,
            @Param("academicYearId") Long academicYearId
    );

    @EntityGraph(attributePaths = {"role", "region", "msu", "educationalOrganization", "educationalOrganization.msu"})
    @Override
    Page<User> findAll(Specification<User> spec, Pageable pageable);
    @EntityGraph(attributePaths = {"role", "region", "msu", "educationalOrganization", "educationalOrganization.msu"})
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdWithRegistrationDetails(@Param("id") Long id);

    /**
     * Загружает пользователя вместе со всей организационной структурой.
     */
    @EntityGraph(attributePaths = {
            "role",
            "region",
            "msu",
            "msu.region",
            "educationalOrganization",
            "educationalOrganization.msu",
            "educationalOrganization.msu.region"
    })
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdWithOrganizationContext(@Param("id") Long id);

    boolean existsByEmailAndIdNot(String email, Long id);

    long countByRegion_IdAndRole_CodeAndAccountStatusIn(
            Long regionId,
            RoleCode roleCode,
            List<AccountStatus> statuses
    );

    List<User> findAllByRole_CodeAndEducationalOrganization_IdAndAccountStatusAndBlockedFalse(RoleCode roleCode, Long organizationId, AccountStatus status);
    List<User> findAllByRole_CodeAndMsu_IdAndAccountStatusAndBlockedFalse(RoleCode roleCode, Long msuId, AccountStatus status);
    List<User> findAllByRole_CodeAndRegion_IdAndAccountStatusAndBlockedFalse(RoleCode roleCode, Long regionId, AccountStatus status);

    Optional<User> findFirstByRegion_IdAndRole_CodeOrderByIdAsc(
            Long regionId,
            RoleCode roleCode
    );

    @EntityGraph(attributePaths = {
            "role", "region", "msu", "educationalOrganization", "educationalOrganization.msu"
    })
    List<User> findAllByRegion_IdAndRole_CodeInOrderByLastNameAscFirstNameAscMiddleNameAsc(
            Long regionId,
            Collection<RoleCode> roleCodes
    );
}

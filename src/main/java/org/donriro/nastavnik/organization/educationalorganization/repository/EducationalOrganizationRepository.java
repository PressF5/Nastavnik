package org.donriro.nastavnik.organization.educationalorganization.repository;

import jakarta.persistence.LockModeType;
import org.donriro.nastavnik.organization.educationalorganization.entity.EducationalOrganization;
import org.donriro.nastavnik.user.role.RoleCode;
import org.donriro.nastavnik.user.status.AccountStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface EducationalOrganizationRepository extends JpaRepository<EducationalOrganization, Long>, JpaSpecificationExecutor<EducationalOrganization> {
    boolean existsByMsuId(Long msuId);
    List<EducationalOrganization> findAllByMsuIdOrderByNameAsc(Long msuId);
    boolean existsByIdAndMsuId(Long id, Long msuId);
    boolean existsByIdAndMsuRegionId(Long id, Long regionId);

    /**
     * ОО, в которых ещё нет администратора с активной заявкой
     * или подтверждённым аккаунтом.
     */
    @Query("""
                select eo
                from EducationalOrganization eo
                where eo.msu.id = :msuId
                  and not exists (
                      select u.id
                      from User u
                      where u.role.code = :roleCode
                        and u.educationalOrganization.id = eo.id
                        and u.accountStatus in :statuses
                  )
                order by eo.name
            """)
    List<EducationalOrganization> findAvailableForOoAdmin(
            @Param("msuId") Long msuId,
            @Param("roleCode") RoleCode roleCode,
            @Param("statuses") Collection<AccountStatus> statuses
    );

    /**
     * Блокирует выбранную ОО на время транзакции регистрации.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
                select eo
                from EducationalOrganization eo
                where eo.id = :id
                  and eo.msu.id = :msuId
            """)
    Optional<EducationalOrganization> findByIdAndMsuIdForUpdate(
            @Param("id") Long id,
            @Param("msuId") Long msuId
    );

    @Query("""
                select eo
                from EducationalOrganization eo
                join fetch eo.msu
                where eo.id = :id
            """)
    Optional<EducationalOrganization> findByIdWithMsu(@Param("id") Long id);

    /**
     * Полный список ОО региона с предварительной загрузкой МСУ,
     * чтобы DTO можно было безопасно сформировать после закрытия сессии.
     */
    @Query("""
                select eo
                from EducationalOrganization eo
                join fetch eo.msu msu
                where msu.region.id = :regionId
                order by eo.name
            """)
    List<EducationalOrganization> findAllByRegionIdWithMsu(@Param("regionId") Long regionId);

    @EntityGraph(attributePaths = {"msu"})
    Page<EducationalOrganization> findAll(Specification<EducationalOrganization> specification, Pageable pageable);
}

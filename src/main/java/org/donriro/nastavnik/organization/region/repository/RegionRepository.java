package org.donriro.nastavnik.organization.region.repository;

import jakarta.persistence.LockModeType;
import org.donriro.nastavnik.organization.region.entity.Region;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface RegionRepository extends JpaRepository<Region, Long> {

    Optional<Region> findByCode(Integer code);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Region r where r.code = :code")
    Optional<Region> findByCodeForUpdate(@Param("code") Integer code);
}
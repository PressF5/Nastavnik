package org.donriro.nastavnik.program.repository;

import org.donriro.nastavnik.program.entity.ProfessionalDeficitReview;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ProfessionalDeficitReviewRepository extends JpaRepository<ProfessionalDeficitReview, Long> {

    @EntityGraph(attributePaths = "reviewer")
    List<ProfessionalDeficitReview> findAllByDeficit_IdOrderByCreatedAtDesc(Long deficitId);
}
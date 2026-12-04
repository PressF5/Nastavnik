package org.donriro.nastavnik.program.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.donriro.nastavnik.config.common.persistence.BaseEntity;
import org.donriro.nastavnik.program.status.ProfessionalDeficitReviewDecision;
import org.donriro.nastavnik.user.entity.User;

@Entity
@Table(name = "professional_deficit_review")
@Getter
@Setter
@NoArgsConstructor
public class ProfessionalDeficitReview extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "deficit_id", nullable = false)
    private ProfessionalDeficit deficit;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reviewer_id", nullable = false)
    private User reviewer;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ProfessionalDeficitReviewDecision decision;

    @Column(columnDefinition = "TEXT")
    private String comment;
}
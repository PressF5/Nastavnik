package org.donriro.nastavnik.program.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.donriro.nastavnik.config.common.persistence.BaseEntity;
import org.donriro.nastavnik.program.status.ProfessionalDeficitStatus;
import org.donriro.nastavnik.user.entity.User;

@Entity
@Table(name = "professional_deficit")
@Getter
@Setter
@NoArgsConstructor
public class ProfessionalDeficit extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "program_id", nullable = false)
    private MentorshipProgram program;

    @Column(nullable = false, length = 300)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(name = "diagnostic_result", nullable = false, columnDefinition = "TEXT")
    private String diagnosticResult;

    @Column(name = "target_result", nullable = false, columnDefinition = "TEXT")
    private String targetResult;

    @Column
    private Integer priority;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ProfessionalDeficitStatus status;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false)
    private User createdBy;
}
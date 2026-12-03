package org.donriro.nastavnik.program.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.donriro.nastavnik.config.common.persistence.BaseEntity;
import org.donriro.nastavnik.program.status.ProgramApprovalDecision;
import org.donriro.nastavnik.program.status.ProgramApprovalSide;
import org.donriro.nastavnik.user.entity.User;

@Entity
@Table(name = "program_approval")
@Getter
@Setter
@NoArgsConstructor
public class ProgramApproval extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "program_id", nullable = false)
    private MentorshipProgram program;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reviewer_id", nullable = false)
    private User reviewer;

    @Enumerated(EnumType.STRING)
    @Column(name = "reviewer_side", nullable = false, length = 20)
    private ProgramApprovalSide reviewerSide;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ProgramApprovalDecision decision;

    @Column(columnDefinition = "TEXT")
    private String comment;
}
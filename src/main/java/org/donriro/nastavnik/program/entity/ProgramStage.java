package org.donriro.nastavnik.program.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.donriro.nastavnik.config.common.persistence.BaseEntity;
import org.donriro.nastavnik.program.status.ProgramStageType;

import java.time.LocalDate;

@Entity
@Table(name = "program_stage")
@Getter
@Setter
@NoArgsConstructor
public class ProgramStage extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "program_id", nullable = false)
    private MentorshipProgram program;

    @Enumerated(EnumType.STRING)
    @Column(name = "stage_type", nullable = false, length = 30)
    private ProgramStageType stageType;

    @Column(nullable = false, length = 300)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(columnDefinition = "TEXT")
    private String directions;

    @Column(name = "mentor_activities", columnDefinition = "TEXT")
    private String mentorActivities;

    @Column(name = "mentee_activities", columnDefinition = "TEXT")
    private String menteeActivities;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(name = "expected_results", columnDefinition = "TEXT")
    private String expectedResults;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder;
}
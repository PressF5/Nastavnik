package org.donriro.nastavnik.program.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.donriro.nastavnik.config.common.persistence.BaseEntity;
import org.donriro.nastavnik.mentorship.entity.Mentorship;
import org.donriro.nastavnik.program.status.ProgramCompletionType;
import org.donriro.nastavnik.program.status.ProgramStatus;
import org.donriro.nastavnik.user.entity.User;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "mentorship_program")
@Getter
@Setter
@NoArgsConstructor
public class MentorshipProgram extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "mentorship_id", nullable = false, unique = true)
    private Mentorship mentorship;

    @Column(nullable = false, length = 300)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String goal;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private ProgramStatus status = ProgramStatus.DRAFT;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "completion_type", length = 30)
    private ProgramCompletionType completionType;

    @Column(name = "completion_reason", columnDefinition = "TEXT")
    private String completionReason;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "curator_user_id", nullable = false)
    private User curator;

    @Column(name = "curator_name", nullable = false, length = 300)
    private String curatorName;

    @OneToMany(mappedBy = "program", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder ASC")
    private List<ProgramStage> stages = new ArrayList<>();

    @OneToMany(mappedBy = "program", cascade = CascadeType.ALL)
    @OrderBy("createdAt ASC")
    private List<ProgramApproval> approvals = new ArrayList<>();

    @OneToMany(mappedBy = "program", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("createdAt ASC")
    private List<ProgramEvent> events = new ArrayList<>();

    @Column(name = "final_conclusion", columnDefinition = "TEXT")
    private String finalConclusion;
}

package org.donriro.nastavnik.program.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.donriro.nastavnik.config.common.persistence.BaseEntity;
import org.donriro.nastavnik.event.entity.Event;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(
        name = "program_event",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_program_event",
                        columnNames = {"program_id", "event_id"}
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
public class ProgramEvent extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "program_id", nullable = false)
    private MentorshipProgram program;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @Column(name = "participation_result", columnDefinition = "TEXT")
    private String participationResult;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @OneToMany(mappedBy = "programEvent", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ProgramTaskEvent> taskLinks = new ArrayList<>();
}

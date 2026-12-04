package org.donriro.nastavnik.program.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.donriro.nastavnik.config.common.persistence.BaseEntity;

@Entity
@Table(
        name = "program_task_event",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_program_task_event",
                        columnNames = {"task_id", "program_event_id"}
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
public class ProgramTaskEvent extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "task_id", nullable = false)
    private ProgramTask task;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "program_event_id", nullable = false)
    private ProgramEvent programEvent;
}

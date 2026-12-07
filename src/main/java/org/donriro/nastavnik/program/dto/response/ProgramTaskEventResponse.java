package org.donriro.nastavnik.program.dto.response;

import org.donriro.nastavnik.program.entity.ProgramTaskEvent;

import java.time.Instant;

public record ProgramTaskEventResponse(
        Long id,
        Long taskId,
        ProgramEventResponse programEvent,
        Instant createdAt

) {

    public static ProgramTaskEventResponse from(ProgramTaskEvent link) {
        return new ProgramTaskEventResponse(
                link.getId(),
                link.getTask().getId(),
                ProgramEventResponse.from(link.getProgramEvent()),
                link.getCreatedAt()
        );
    }
}
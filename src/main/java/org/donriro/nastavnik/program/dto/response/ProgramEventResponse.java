package org.donriro.nastavnik.program.dto.response;

import org.donriro.nastavnik.event.entity.Event;
import org.donriro.nastavnik.event.entity.EventMaterialLink;
import org.donriro.nastavnik.event.entity.EventSpeaker;
import org.donriro.nastavnik.event.status.EventFormat;
import org.donriro.nastavnik.event.status.EventLevel;
import org.donriro.nastavnik.program.entity.ProgramEvent;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

public record ProgramEventResponse(

        Long id,
        Long programId,
        EventDetailsResponse event,
        String participationResult,
        String notes,
        Instant createdAt,
        Instant updatedAt

) {

    public static ProgramEventResponse from(
            ProgramEvent programEvent,
            EventDetailsResponse eventDetails
    ) {
        return new ProgramEventResponse(
                programEvent.getId(),
                programEvent.getProgram().getId(),
                eventDetails,
                programEvent.getParticipationResult(),
                programEvent.getNotes(),
                programEvent.getCreatedAt(),
                programEvent.getUpdatedAt()
        );
    }

    public record EventDetailsResponse(
            Long id,
            String name,
            String description,
            EventLevel level,
            EventFormat format,
            LocalDateTime startAt,
            LocalDateTime endAt,
            String location,
            String organizerPersonName,
            String organizerOrganizationName,
            String url,
            boolean active,
            Long academicYearId,
            String academicYearName,
            List<SpeakerResponse> speakers,
            List<MaterialResponse> materialLinks
    ) {

        public static EventDetailsResponse from(
                Event event,
                List<EventSpeaker> speakers,
                List<EventMaterialLink> materialLinks
        ) {
            return new EventDetailsResponse(
                    event.getId(),
                    event.getName(),
                    event.getDescription(),
                    event.getLevel(),
                    event.getFormat(),
                    event.getStartAt(),
                    event.getEndAt(),
                    event.getLocation(),
                    event.getOrganizerPersonName(),
                    event.getOrganizerOrganizationName(),
                    event.getUrl(),
                    event.isActive(),
                    event.getAcademicYear().getId(),
                    event.getAcademicYear().getName(),
                    speakers.stream()
                            .map(speaker -> new SpeakerResponse(
                                    speaker.getId(),
                                    speaker.getFullName(),
                                    speaker.getPosition(),
                                    speaker.getSortOrder()
                            ))
                            .toList(),
                    materialLinks.stream()
                            .map(material -> new MaterialResponse(
                                    material.getId(),
                                    material.getName(),
                                    material.getUrl(),
                                    material.getSortOrder()
                            ))
                            .toList()
            );
        }
    }

    public record SpeakerResponse(
            Long id,
            String fullName,
            String position,
            int sortOrder
    ) {
    }

    public record MaterialResponse(
            Long id,
            String name,
            String url,
            int sortOrder
    ) {
    }
}
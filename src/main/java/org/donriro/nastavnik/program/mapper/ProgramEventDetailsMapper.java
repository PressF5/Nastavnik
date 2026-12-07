package org.donriro.nastavnik.program.mapper;

import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.event.entity.Event;
import org.donriro.nastavnik.event.entity.EventMaterialLink;
import org.donriro.nastavnik.event.entity.EventSpeaker;
import org.donriro.nastavnik.event.repository.EventMaterialLinkRepository;
import org.donriro.nastavnik.event.repository.EventSpeakerRepository;
import org.donriro.nastavnik.program.dto.response.ProgramEventResponse;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class ProgramEventDetailsMapper {

    private final EventSpeakerRepository speakerRepository;
    private final EventMaterialLinkRepository materialLinkRepository;

    /**
     * Формирует подробную информацию о мероприятиях.
     *
     * Спикеры и материалы загружаются пакетно для всего списка мероприятий.
     */
    public Map<Long, ProgramEventResponse.EventDetailsResponse> toMap(Collection<Event> events) {
        if (events == null || events.isEmpty()) {
            return Map.of();
        }

        Map<Long, Event> eventsById = events.stream()
                .collect(Collectors.toMap(Event::getId, Function.identity(), (first, second) -> first));

        List<Long> eventIds = List.copyOf(eventsById.keySet());

        Map<Long, List<EventSpeaker>> speakersByEventId =
                speakerRepository
                        .findAllByEvent_IdInOrderByEvent_IdAscSortOrderAscIdAsc(eventIds)
                        .stream()
                        .collect(Collectors.groupingBy(speaker -> speaker.getEvent().getId()));

        Map<Long, List<EventMaterialLink>> materialsByEventId =
                materialLinkRepository
                        .findAllByEvent_IdInOrderByEvent_IdAscSortOrderAscIdAsc(eventIds)
                        .stream()
                        .collect(Collectors.groupingBy(material -> material.getEvent().getId()));

        return eventsById.values()
                .stream()
                .collect(Collectors.toMap(
                        Event::getId,
                        event -> ProgramEventResponse.EventDetailsResponse.from(event,
                                speakersByEventId.getOrDefault(event.getId(), List.of()),
                                materialsByEventId.getOrDefault(event.getId(), List.of()))));
    }
}

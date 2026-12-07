package org.donriro.nastavnik.program.service;

import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.event.entity.Event;
import org.donriro.nastavnik.event.repository.EventRepository;
import org.donriro.nastavnik.event.status.EventLevel;
import org.donriro.nastavnik.mentorship.entity.AcademicYear;
import org.donriro.nastavnik.mentorship.repository.AcademicYearRepository;
import org.donriro.nastavnik.notification.service.NotificationService;
import org.donriro.nastavnik.notification.status.NotificationType;
import org.donriro.nastavnik.program.dto.request.AddProgramEventRequest;
import org.donriro.nastavnik.program.dto.request.UpdateProgramEventRequest;
import org.donriro.nastavnik.program.dto.response.ProgramEventResponse;
import org.donriro.nastavnik.program.dto.response.ProgramTaskEventResponse;
import org.donriro.nastavnik.program.entity.*;
import org.donriro.nastavnik.program.mapper.ProgramEventDetailsMapper;
import org.donriro.nastavnik.program.repository.*;
import org.donriro.nastavnik.program.status.*;
import org.donriro.nastavnik.security.principal.CustomUserDetails;
import org.donriro.nastavnik.user.entity.User;
import org.donriro.nastavnik.user.role.RoleCode;
import org.donriro.nastavnik.user.status.AccountStatus;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDate;
import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProgramEventService {

    private final Clock platformClock;

    private final MentorshipProgramRepository programRepository;
    private final ProgramEventRepository programEventRepository;
    private final ProgramTaskEventRepository taskEventRepository;
    private final ProgramTaskRepository taskRepository;
    private final EventRepository eventRepository;
    private final AcademicYearRepository academicYearRepository;
    private final ProgramChangeHistoryRepository historyRepository;
    private final NotificationService notificationService;
    private final ProgramEventDetailsMapper eventDetailsMapper;

    /**
     * Возвращает мероприятия, которые можно добавить в ППН.
     */
    public List<ProgramEventResponse.EventDetailsResponse> getAvailable(Long programId) {
        User actor = getCurrentUser();

        requireActiveAccount(actor);

        MentorshipProgram program = findProgram(programId);

        requireParticipant(program, actor);

        AcademicYear academicYear = requireCurrentAcademicYear(program);

        Long regionId = program.getMentorship().getMsu().getRegion().getId();
        Long msuId = program.getMentorship().getMsu().getId();

        Set<Long> linkedEventIds = new HashSet<>(programEventRepository.findEventIdsByProgramId(programId));

        List<Event> events = eventRepository.findAvailableForMentorship(regionId, msuId, academicYear.getId());

        List<Event> availableEvents = events.stream()
                .filter(event -> !linkedEventIds.contains(event.getId()))
                .toList();

        Map<Long, ProgramEventResponse.EventDetailsResponse> eventDetails = eventDetailsMapper.toMap(availableEvents);

        return availableEvents.stream()
                .map(event -> eventDetails.get(event.getId()))
                .toList();
    }

    /**
     * Возвращает мероприятия, уже добавленные в ППН.
     */
    public List<ProgramEventResponse> getAll(Long programId) {
        User actor = getCurrentUser();

        requireActiveAccount(actor);

        MentorshipProgram program = findProgram(programId);

        requireParticipant(program, actor);

        List<ProgramEvent> programEvents = programEventRepository.findAllByProgram_IdOrderByEvent_StartAtAsc(programId);

        Map<Long, ProgramEventResponse.EventDetailsResponse> eventDetails =
                eventDetailsMapper.toMap(
                        programEvents.stream()
                                .map(ProgramEvent::getEvent)
                                .toList()
                );

        return programEvents.stream()
                .map(programEvent -> ProgramEventResponse.from(
                        programEvent,
                        eventDetails.get(programEvent.getEvent().getId())))
                .toList();
    }

    /**
     * Добавляет мероприятие в ППН.
     */
    @Transactional
    public ProgramEventResponse add(Long programId, AddProgramEventRequest request) {
        User mentor = getCurrentUser();

        requireRole(mentor, RoleCode.MENTOR);
        requireActiveAccount(mentor);

        MentorshipProgram program = findProgramForUpdate(programId);

        requireMentor(program, mentor);
        requireProgramInProgress(program);

        AcademicYear academicYear = requireCurrentAcademicYear(program);

        Event event = eventRepository.findById(request.eventId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Мероприятие не найдено."));

        validateEventAvailability(program, academicYear, event);

        if (programEventRepository.existsByProgram_IdAndEvent_Id(programId, event.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Это мероприятие уже добавлено в ППН.");
        }

        ProgramEvent programEvent = new ProgramEvent();
        programEvent.setProgram(program);
        programEvent.setEvent(event);

        ProgramEvent saved = programEventRepository.save(programEvent);

        saveHistory(
                program,
                saved.getId(),
                ProgramChangeEntityType.PROGRAM_EVENT,
                ProgramChangeAction.CREATED,
                null,
                createSnapshot(saved),
                mentor
        );

        notifyOtherParticipant(
                program,
                mentor,
                NotificationType.PROGRAM_EVENT_ADDED,
                "В ППН добавлено мероприятие",
                actorName(mentor) + " добавил(а) мероприятие: " + event.getName(),
                "PROGRAM_EVENT",
                saved.getId()
        );

        ProgramEventResponse.EventDetailsResponse eventDetails = eventDetailsMapper.toMap(List.of(saved.getEvent())).get(saved.getEvent().getId());

        return ProgramEventResponse.from(saved, eventDetails);
    }

    /**
     * Обновляет результат участия и примечания наставника.
     */
    @Transactional
    public ProgramEventResponse update(Long programId, Long programEventId, UpdateProgramEventRequest request) {
        User mentor = getCurrentUser();

        requireRole(mentor, RoleCode.MENTOR);
        requireActiveAccount(mentor);

        MentorshipProgram program = findProgramForUpdate(programId);

        requireMentor(program, mentor);
        requireProgramInProgress(program);

        ProgramEvent programEvent = findProgramEventForUpdate(programId, programEventId);

        Map<String, Object> oldValues = createSnapshot(programEvent);

        programEvent.setParticipationResult(normalizeText(request.participationResult()));
        programEvent.setNotes(normalizeText(request.notes()));

        Map<String, Object> newValues = createSnapshot(programEvent);

        saveHistory(
                program,
                programEvent.getId(),
                ProgramChangeEntityType.PROGRAM_EVENT,
                ProgramChangeAction.UPDATED,
                oldValues,
                newValues,
                mentor
        );

        notifyOtherParticipant(
                program,
                mentor,
                NotificationType.PROGRAM_EVENT_UPDATED,
                "Обновлена информация о мероприятии",
                actorName(mentor) + " обновил(а) информацию о мероприятии: " + programEvent.getEvent().getName(),
                "PROGRAM_EVENT",
                programEvent.getId()
        );

        ProgramEventResponse.EventDetailsResponse eventDetails = eventDetailsMapper.toMap(List.of(programEvent.getEvent()))
                .get(programEvent.getEvent().getId());

        return ProgramEventResponse.from(programEvent, eventDetails);
    }

    /**
     * Удаляет мероприятие из ППН.
     * Сначала необходимо удалить его связи с задачами.
     */
    @Transactional
    public void delete(Long programId, Long programEventId) {
        User mentor = getCurrentUser();

        requireRole(mentor, RoleCode.MENTOR);
        requireActiveAccount(mentor);

        MentorshipProgram program = findProgramForUpdate(programId);

        requireMentor(program, mentor);
        requireProgramInProgress(program);

        ProgramEvent programEvent = findProgramEventForUpdate(programId, programEventId);

        if (taskEventRepository.existsByProgramEvent_Id(programEventId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Сначала удалите связи этого мероприятия с задачами ППН.");
        }

        Map<String, Object> oldValues = createSnapshot(programEvent);

        saveHistory(
                program,
                programEvent.getId(),
                ProgramChangeEntityType.PROGRAM_EVENT,
                ProgramChangeAction.DELETED,
                oldValues,
                null,
                mentor
        );

        String eventName = programEvent.getEvent().getName();

        programEventRepository.delete(programEvent);

        notifyOtherParticipant(
                program,
                mentor,
                NotificationType.PROGRAM_EVENT_REMOVED,
                "Мероприятие удалено из ППН",
                actorName(mentor) + " удалил(а) мероприятие из ППН: " + eventName,
                "PROGRAM_EVENT",
                programEventId
        );
    }

    /**
     * Привязывает мероприятие из ППН к задаче.
     */
    @Transactional
    public ProgramTaskEventResponse addToTask(Long programId, Long taskId, Long programEventId) {
        User mentor = getCurrentUser();

        requireRole(mentor, RoleCode.MENTOR);
        requireActiveAccount(mentor);

        // Сначала блокируем ППН, затем задачу.
        MentorshipProgram program = findProgramForUpdate(programId);
        requireProgramInProgress(program);

        ProgramTask task = findTaskForUpdate(programId, taskId);
        requireMentor(program, mentor);
        requireEditableTask(task);

        ProgramEvent programEvent = findProgramEvent(programEventId, programId);

        if (taskEventRepository.findByTask_IdAndProgramEvent_Id(taskId, programEventId).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Это мероприятие уже привязано к задаче.");
        }

        ProgramTaskEvent link = new ProgramTaskEvent();
        link.setTask(task);
        link.setProgramEvent(programEvent);

        ProgramTaskEvent saved = taskEventRepository.save(link);

        Map<String, Object> newValues = Map.of(
                "taskId", taskId,
                "taskTitle", task.getTitle(),
                "programEventId", programEventId,
                "eventId", programEvent.getEvent().getId(),
                "eventName", programEvent.getEvent().getName()
        );

        saveHistory(
                task.getProgram(),
                saved.getId(),
                ProgramChangeEntityType.TASK_EVENT,
                ProgramChangeAction.CREATED,
                null,
                newValues,
                mentor
        );

        notifyOtherParticipant(
                task.getProgram(),
                mentor,
                NotificationType.TASK_EVENT_ADDED,
                "К задаче привязано мероприятие",
                actorName(mentor) + " привязал(а) мероприятие к задаче: " + task.getTitle(),
                "TASK_EVENT",
                saved.getId()
        );

        ProgramEventResponse.EventDetailsResponse eventDetails = eventDetailsMapper.toMap(List.of(saved.getProgramEvent().getEvent()))
                        .get(saved.getProgramEvent().getEvent().getId());

        return ProgramTaskEventResponse.from(saved, eventDetails);
    }

    /**
     * Удаляет связь мероприятия с задачей.
     * Само мероприятие из ППН при этом остаётся.
     */
    @Transactional
    public void removeFromTask(Long programId, Long taskId, Long programEventId) {
        User mentor = getCurrentUser();

        requireRole(mentor, RoleCode.MENTOR);
        requireActiveAccount(mentor);

        // Сначала блокируем ППН, затем задачу.
        MentorshipProgram program = findProgramForUpdate(programId);
        requireProgramInProgress(program);

        ProgramTask task = findTaskForUpdate(programId, taskId);
        requireMentor(program, mentor);
        requireEditableTask(task);

        ProgramTaskEvent link = taskEventRepository
                .findByTask_IdAndProgramEvent_Id(taskId, programEventId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Связь мероприятия с задачей не найдена."));

        if (!link.getProgramEvent().getProgram().getId().equals(programId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Мероприятие не найдено в указанной ППН.");
        }

        Map<String, Object> oldValues = Map.of(
                "taskId", taskId,
                "taskTitle", task.getTitle(),
                "programEventId", programEventId,
                "eventId", link.getProgramEvent().getEvent().getId(),
                "eventName", link.getProgramEvent().getEvent().getName()
        );

        saveHistory(
                task.getProgram(),
                link.getId(),
                ProgramChangeEntityType.TASK_EVENT,
                ProgramChangeAction.DELETED,
                oldValues,
                null,
                mentor
        );

        taskEventRepository.delete(link);

        notifyOtherParticipant(
                task.getProgram(),
                mentor,
                NotificationType.TASK_EVENT_REMOVED,
                "Мероприятие отвязано от задачи",
                actorName(mentor) + " отвязал(а) мероприятие от задачи: " + task.getTitle(),
                "TASK_EVENT",
                link.getId()
        );
    }

    private void validateEventAvailability(MentorshipProgram program, AcademicYear academicYear, Event event) {
        if (!event.isActive()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Нельзя добавить неактивное мероприятие.");
        }

        if (!event.getAcademicYear().getId().equals(academicYear.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Мероприятие относится к другому учебному году.");
        }

        Long regionId = program.getMentorship().getMsu().getRegion().getId();
        Long msuId = program.getMentorship().getMsu().getId();

        if (!event.getRegion().getId().equals(regionId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Мероприятие относится к другому региону.");
        }

        if (event.getLevel() == EventLevel.MUNICIPAL) {
            if (event.getMsu() == null || !event.getMsu().getId().equals(msuId)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Муниципальное мероприятие недоступно для этой пары.");
            }
        } else if (event.getLevel() != EventLevel.FEDERAL && event.getLevel() != EventLevel.REGIONAL) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Недопустимый уровень мероприятия.");
        }
    }

    /**
     * Проверяет, что учебный год пары совпадает с текущим опубликованным годом.
     */
    private AcademicYear requireCurrentAcademicYear(MentorshipProgram program) {
        LocalDate today = LocalDate.now(platformClock);

        AcademicYear currentYear = academicYearRepository.findByDate(today)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "На текущую дату нет действующего учебного года."));

        AcademicYear programYear = program.getMentorship().getAcademicYear();

        if (!programYear.getId().equals(currentYear.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Добавлять новые мероприятия можно только в течение учебного года этой пары.");
        }

        return programYear;
    }

    private void requireEditableTask(ProgramTask task) {
        requireProgramInProgress(task.getProgram());

        ProgramTaskStatus status = task.getStatus();

        if (status != ProgramTaskStatus.PLANNED
                && status != ProgramTaskStatus.IN_PROGRESS
                && status != ProgramTaskStatus.REVISION_REQUIRED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Изменять связи мероприятий можно только у задачи, находящейся в работе.");
        }
    }

    private void requireProgramInProgress(MentorshipProgram program) {
        if (program.getStatus() != ProgramStatus.IN_PROGRESS) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Изменять мероприятия можно только в ППН, находящейся в реализации.");
        }
    }

    private void requireParticipant(MentorshipProgram program, User actor) {
        Long actorId = actor.getId();

        boolean isMentor = program.getMentorship()
                .getMentor()
                .getId()
                .equals(actorId);

        boolean isMentee = program.getMentorship()
                .getMentee()
                .getId()
                .equals(actorId);

        if (!isMentor && !isMentee) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "У вас нет доступа к этой ППН.");
        }
    }

    private void requireMentor(MentorshipProgram program, User mentor) {
        if (!program.getMentorship().getMentor().getId().equals(mentor.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Вы не являетесь наставником этой пары.");
        }
    }

    private void requireRole(User user, RoleCode expectedRole) {
        if (user.getRole() == null || user.getRole().getCode() != expectedRole) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Недостаточно прав для выполнения операции.");
        }
    }

    private void requireActiveAccount(User user) {
        if (user.isBlocked() || user.getAccountStatus() != AccountStatus.ACCEPTED) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Учётная запись должна быть подтверждена и не заблокирована.");
        }
    }

    private MentorshipProgram findProgram(Long programId) {
        return programRepository.findById(programId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "ППН не найдена."));
    }

    private MentorshipProgram findProgramForUpdate(Long programId) {
        return programRepository.findByIdForUpdate(programId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "ППН не найдена."));
    }

    private ProgramEvent findProgramEvent(Long programEventId, Long programId) {
        return programEventRepository.findByIdAndProgram_Id(programEventId, programId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Мероприятие не найдено в указанной ППН."));
    }

    private ProgramEvent findProgramEventForUpdate(Long programId, Long programEventId) {
        return programEventRepository.findByIdAndProgramIdForUpdate(programEventId, programId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Мероприятие не найдено в указанной ППН."));
    }

    private ProgramTask findTaskForUpdate(Long programId, Long taskId) {
        return taskRepository.findByIdAndProgramIdForUpdate(programId, taskId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Задача не найдена в указанной ППН."));
    }

    private Map<String, Object> createSnapshot(ProgramEvent programEvent) {
        Map<String, Object> values = new LinkedHashMap<>();

        values.put("eventId", programEvent.getEvent().getId());
        values.put("eventName", programEvent.getEvent().getName());
        values.put("participationResult", programEvent.getParticipationResult());
        values.put("notes", programEvent.getNotes());

        return values;
    }

    private void saveHistory(
            MentorshipProgram program,
            Long entityId,
            ProgramChangeEntityType entityType,
            ProgramChangeAction action,
            Map<String, Object> oldValues,
            Map<String, Object> newValues,
            User actor
    ) {
        ProgramChangeHistory history = new ProgramChangeHistory();
        history.setProgram(program);
        history.setEntityId(entityId);
        history.setEntityType(entityType);
        history.setAction(action);
        history.setOldValues(oldValues);
        history.setNewValues(newValues);
        history.setChangedBy(actor);

        historyRepository.save(history);
    }

    private void notifyOtherParticipant(
            MentorshipProgram program,
            User actor,
            NotificationType type,
            String title,
            String message,
            String entityType,
            Long entityId
    ) {
        User mentor = program.getMentorship().getMentor();
        User mentee = program.getMentorship().getMentee();

        User recipient = actor.getId().equals(mentor.getId()) ? mentee : mentor;

        notificationService.create(
                recipient,
                actor,
                type,
                title,
                message,
                entityType,
                entityId
        );
    }

    private String normalizeText(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String actorName(User user) {
        return String.join(" ",
                        user.getLastName(),
                        user.getFirstName(),
                        user.getMiddleName() == null ? "" : user.getMiddleName())
                .trim()
                .replaceAll("\\s+", " ");
    }

    private User getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null || !(authentication.getPrincipal() instanceof CustomUserDetails userDetails)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Необходимо авторизоваться.");
        }

        return userDetails.getUser();
    }
}
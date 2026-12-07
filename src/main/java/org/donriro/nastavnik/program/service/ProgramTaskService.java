package org.donriro.nastavnik.program.service;

import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.event.entity.Event;
import org.donriro.nastavnik.mentorship.entity.AcademicYear;
import org.donriro.nastavnik.mentorship.repository.AcademicYearRepository;
import org.donriro.nastavnik.notification.service.NotificationService;
import org.donriro.nastavnik.notification.status.NotificationType;
import org.donriro.nastavnik.program.dto.request.CreateProgramTaskRequest;
import org.donriro.nastavnik.program.dto.request.ReviewProgramTaskRequest;
import org.donriro.nastavnik.program.dto.request.UpdateProgramTaskRequest;
import org.donriro.nastavnik.program.dto.request.UpdateProgramTaskResultRequest;
import org.donriro.nastavnik.program.dto.response.ProgramEventResponse;
import org.donriro.nastavnik.program.dto.response.ProgramTaskDeficitResponse;
import org.donriro.nastavnik.program.dto.response.ProgramTaskEventResponse;
import org.donriro.nastavnik.program.dto.response.ProgramTaskResponse;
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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProgramTaskService {

    private final Clock platformClock;
    private final AcademicYearRepository academicYearRepository;
    private final ProgramTaskRepository taskRepository;
    private final MentorshipProgramRepository programRepository;
    private final ProgramChangeHistoryRepository historyRepository;
    private final NotificationService notificationService;
    private final ProfessionalDeficitRepository deficitRepository;
    private final ProgramTaskEventRepository taskEventRepository;
    private final ProgramEventDetailsMapper eventDetailsMapper;

    /**
     * Создаёт задачу в конкретном этапе ППН.
     * Создавать задачи может только наставник после согласования программы.
     */
    @Transactional
    public ProgramTaskResponse create(Long programId, Long stageId, CreateProgramTaskRequest request) {
        User mentor = getCurrentUser();

        requireRole(mentor, RoleCode.MENTOR);
        requireActiveAccount(mentor);

        MentorshipProgram program = programRepository.findByIdForUpdate(programId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "ППН не найдена."));

        if (!program.getMentorship().getMentor().getId().equals(mentor.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Вы не являетесь наставником этой пары.");
        }

        if (program.getStatus() != ProgramStatus.IN_PROGRESS) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Создавать задачи можно только в согласованной ППН, находящейся в реализации.");
        }

        // Новые задачи разрешено создавать только в течение учебного года пары.
        requireCurrentAcademicYear(program);

        ProgramStage stage = program.getStages().stream()
                .filter(item -> item.getId().equals(stageId))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Этап не найден в указанной ППН."));

        validateTaskDates(request.startDate(), request.dueDate(), program, stage);

        List<ProfessionalDeficit> selectedDeficits = resolveApprovedDeficits(programId, request.deficitIds());

        ProgramTask task = new ProgramTask();
        task.setProgram(program);
        task.setStage(stage);
        task.setTitle(request.title().trim());
        task.setDirection(normalizeText(request.direction()));
        task.setDescription(normalizeText(request.description()));
        task.setGoal(request.goal().trim());
        task.setMentorActivity(normalizeText(request.mentorActivity()));
        task.setMenteeActivity(normalizeText(request.menteeActivity()));
        task.setStartDate(request.startDate());
        task.setDueDate(request.dueDate());
        task.setExpectedResult(request.expectedResult().trim());
        task.setStatus(ProgramTaskStatus.PLANNED);
        task.setCreatedBy(mentor);

        // Привязываем к задаче согласованные профессиональные дефициты.
        for (ProfessionalDeficit deficit : selectedDeficits) {
            ProgramTaskDeficit link = new ProgramTaskDeficit();
            link.setTask(task);
            link.setDeficit(deficit);

            task.getDeficitLinks().add(link);
        }

        ProgramTask savedTask = taskRepository.save(task);

        // Сохраняем создание задачи в общей истории ППН.
        saveCreationHistory(savedTask, mentor);

        // Уведомляем наставляемого о назначенной задаче.
        notificationService.create(
                program.getMentorship().getMentee(),
                mentor,
                NotificationType.TASK_ASSIGNED,
                "Назначена новая задача",
                "Наставник добавил новую задачу в программу наставничества: " + savedTask.getTitle(),
                "TASK",
                savedTask.getId()
        );

        return toResponse(savedTask);
    }

    /**
     * Изменяет параметры задачи наставником.
     *
     * Наставник может изменить этап, содержание, сроки и связанные
     * согласованные профессиональные дефициты.
     *
     * Результаты, заполненные наставляемым, и статус задачи не изменяются.
     */
    @Transactional
    public ProgramTaskResponse update(Long programId, Long taskId, UpdateProgramTaskRequest request) {
        User mentor = getCurrentUser();

        requireRole(mentor, RoleCode.MENTOR);
        requireActiveAccount(mentor);

        // Блокируем ППН перед блокировкой задачи.
        MentorshipProgram program = programRepository.findByIdForUpdate(programId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "ППН не найдена."));

        if (program.getStatus() != ProgramStatus.IN_PROGRESS) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Изменять задачи можно только в ППН, находящейся в реализации.");
        }

        ProgramTask task = findTaskForUpdate(programId, taskId);

        requireProgramStatus(task);
        requireMentor(task, mentor);

        if (task.getStatus() != ProgramTaskStatus.PLANNED
                && task.getStatus() != ProgramTaskStatus.IN_PROGRESS
                && task.getStatus() != ProgramTaskStatus.REVISION_REQUIRED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Редактировать можно только задачи, которые ещё не отправлены на проверку или возвращены на доработку.");
        }

        ProgramStage stage = program.getStages()
                .stream()
                .filter(item -> item.getId().equals(request.stageId()))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Этап не найден в указанной ППН."));

        validateTaskDates(request.startDate(), request.dueDate(), program, stage);

        List<ProfessionalDeficit> selectedDeficits =
                resolveApprovedDeficits(programId, request.deficitIds());

        Map<String, Object> oldValues = createTaskSnapshot(task);

        // Обновляем основные параметры задачи.
        task.setStage(stage);
        task.setTitle(request.title().trim());
        task.setDirection(normalizeText(request.direction()));
        task.setDescription(normalizeText(request.description()));
        task.setGoal(request.goal().trim());
        task.setMentorActivity(normalizeText(request.mentorActivity()));
        task.setMenteeActivity(normalizeText(request.menteeActivity()));
        task.setStartDate(request.startDate());
        task.setDueDate(request.dueDate());
        task.setExpectedResult(request.expectedResult().trim());

        // Заменяем связи с профессиональными дефицитами.
        task.getDeficitLinks().clear();

        for (ProfessionalDeficit deficit : selectedDeficits) {
            ProgramTaskDeficit link = new ProgramTaskDeficit();
            link.setTask(task);
            link.setDeficit(deficit);

            task.getDeficitLinks().add(link);
        }

        Map<String, Object> newValues = createTaskSnapshot(task);

        saveTaskHistory(task, mentor, oldValues, newValues);

        notificationService.create(
                program.getMentorship().getMentee(),
                mentor,
                NotificationType.TASK_UPDATED,
                "Изменена задача ППН",
                "Наставник изменил параметры задачи: " + task.getTitle(),
                "TASK",
                task.getId()
        );

        return toResponse(task);
    }

    /**
     * Возвращает все задачи ППН.
     */
    public List<ProgramTaskResponse> getAll(Long programId) {
        User currentUser = getCurrentUser();

        requireActiveAccount(currentUser);

        MentorshipProgram program = findProgram(programId);

        requireProgramParticipant(program, currentUser);

        List<ProgramTask> tasks = taskRepository.findAllByProgram_IdOrderByStage_SortOrderAscDueDateAsc(programId);

        return toResponses(tasks);
    }

    /**
     * Возвращает задачи конкретного этапа ППН.
     */
    public List<ProgramTaskResponse> getByStage(Long programId, Long stageId) {
        User currentUser = getCurrentUser();

        requireActiveAccount(currentUser);

        MentorshipProgram program = findProgram(programId);

        requireProgramParticipant(program, currentUser);

        boolean stageExists = program.getStages()
                .stream()
                .anyMatch(stage -> stage.getId().equals(stageId));

        if (!stageExists) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Этап не найден в указанной ППН.");
        }

        List<ProgramTask> tasks = taskRepository.findAllByProgram_IdAndStage_IdOrderByDueDateAscCreatedAtAsc(programId, stageId);

        return toResponses(tasks);
    }

    @Transactional
    public ProgramTaskResponse updateResult(Long programId, Long taskId, UpdateProgramTaskResultRequest request) {
        User mentee = getCurrentUser();

        requireRole(mentee, RoleCode.MENTEE);
        requireActiveAccount(mentee);

        // Блокируем ППН перед блокировкой задачи.
        MentorshipProgram program = programRepository.findByIdForUpdate(programId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "ППН не найдена."));

        if (program.getStatus() != ProgramStatus.IN_PROGRESS) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Изменять задачи можно только в ППН, находящейся в реализации.");
        }

        ProgramTask task = findTaskForUpdate(programId, taskId);
        requireProgramStatus(task);
        requireMentee(task, mentee);

        if (task.getStatus() != ProgramTaskStatus.PLANNED
                && task.getStatus() != ProgramTaskStatus.IN_PROGRESS
                && task.getStatus() != ProgramTaskStatus.REVISION_REQUIRED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Нельзя редактировать результат задачи в текущем статусе.");
        }

        Map<String, Object> oldValues = createResultSnapshot(task);

        task.setActualResult(request.actualResult().trim());
        task.setExecutionDescription(request.executionDescription().trim());
        task.setStatus(ProgramTaskStatus.IN_PROGRESS);

        Map<String, Object> newValues = createResultSnapshot(task);

        saveTaskHistory(task, mentee, oldValues, newValues);

        return toResponse(task);
    }

    @Transactional
    public ProgramTaskResponse submit(Long programId, Long taskId) {
        User mentee = getCurrentUser();

        requireRole(mentee, RoleCode.MENTEE);
        requireActiveAccount(mentee);

        // Блокируем ППН перед блокировкой задачи.
        MentorshipProgram program = programRepository.findByIdForUpdate(programId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "ППН не найдена."));

        if (program.getStatus() != ProgramStatus.IN_PROGRESS) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Изменять задачи можно только в ППН, находящейся в реализации.");
        }

        ProgramTask task = findTaskForUpdate(programId, taskId);
        requireProgramStatus(task);
        requireMentee(task, mentee);

        if (task.getStatus() != ProgramTaskStatus.IN_PROGRESS) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Отправить наставнику можно только задачу, находящуюся в работе.");
        }

        Map<String, Object> oldValues = createStatusSnapshot(task);

        task.setStatus(ProgramTaskStatus.SUBMITTED);
        task.setReviewComment(null);

        Map<String, Object> newValues = createStatusSnapshot(task);

        saveTaskHistory(task, mentee, oldValues, newValues);

        notificationService.create(
                task.getProgram().getMentorship().getMentor(),
                mentee,
                NotificationType.TASK_SUBMITTED,
                "Результат задачи отправлен",
                "Наставляемый отправил результат задачи на проверку: " + task.getTitle(),
                "TASK",
                task.getId()
        );

        return toResponse(task);
    }

    @Transactional
    public ProgramTaskResponse review(Long programId, Long taskId, ReviewProgramTaskRequest request) {
        User mentor = getCurrentUser();

        requireRole(mentor, RoleCode.MENTOR);
        requireActiveAccount(mentor);

        // Блокируем ППН перед блокировкой задачи.
        MentorshipProgram program = programRepository.findByIdForUpdate(programId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "ППН не найдена."));

        if (program.getStatus() != ProgramStatus.IN_PROGRESS) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Изменять задачи можно только в ППН, находящейся в реализации.");
        }

        ProgramTask task = findTaskForUpdate(programId, taskId);
        requireProgramStatus(task);
        requireMentor(task, mentor);

        if (task.getStatus() != ProgramTaskStatus.SUBMITTED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Проверить можно только отправленную наставляемым задачу.");
        }

        String comment = normalizeText(request.comment());

        if (request.decision() == ProgramTaskReviewDecision.REVISION_REQUESTED && comment == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "При возврате задачи на доработку необходимо указать комментарий.");
        }

        Map<String, Object> oldValues = createReviewSnapshot(task);

        if (request.decision() == ProgramTaskReviewDecision.APPROVED) {
            task.setStatus(ProgramTaskStatus.COMPLETED);
            task.setReviewComment(null);

            notificationService.create(
                    task.getProgram().getMentorship().getMentee(),
                    mentor,
                    NotificationType.TASK_COMPLETED,
                    "Задача выполнена",
                    "Наставник подтвердил выполнение задачи: " + task.getTitle(),
                    "TASK",
                    task.getId());
        } else {
            task.setStatus(ProgramTaskStatus.REVISION_REQUIRED);
            task.setReviewComment(comment);

            notificationService.create(
                    task.getProgram().getMentorship().getMentee(),
                    mentor,
                    NotificationType.TASK_REVISION_REQUIRED,
                    "Задача возвращена на доработку",
                    "Наставник вернул задачу на доработку: " + task.getTitle() + ". Комментарий: " + comment,
                    "TASK",
                    task.getId()
            );
        }

        Map<String, Object> newValues = createReviewSnapshot(task);

        saveTaskHistory(task, mentor, oldValues, newValues);

        return toResponse(task);
    }

    /**
     * Проверяет, что учебный год пары действует на текущую дату.
     */
    private void requireCurrentAcademicYear(MentorshipProgram program) {
        LocalDate today = LocalDate.now(platformClock);

        AcademicYear currentYear = academicYearRepository.findByDate(today)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "На текущую дату нет действующего учебного года."));

        AcademicYear programYear = program.getMentorship().getAcademicYear();

        if (!currentYear.getId().equals(programYear.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Создавать новые задачи можно только в течение учебного года этой пары.");
        }
    }

    /**
     * Проверяет, что все указанные дефициты принадлежат этой ППН
     * и уже согласованы наставником.
     */
    private List<ProfessionalDeficit> resolveApprovedDeficits(Long programId, List<Long> deficitIds) {
        if (deficitIds == null || deficitIds.isEmpty()) {
            return List.of();
        }

        List<Long> uniqueIds = deficitIds.stream()
                .distinct()
                .toList();

        if (uniqueIds.size() != deficitIds.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Список профессиональных дефицитов содержит повторяющиеся идентификаторы.");
        }

        List<ProfessionalDeficit> deficits =
                deficitRepository.findAllByIdInAndProgram_IdAndStatus(uniqueIds, programId, ProfessionalDeficitStatus.APPROVED);

        if (deficits.size() != uniqueIds.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Один или несколько дефицитов не найдены в этой ППН либо ещё не согласованы.");
        }

        return deficits;
    }

    private ProgramTask findTaskForUpdate(Long programId, Long taskId) {
        return taskRepository.findByIdAndProgramIdForUpdate(programId, taskId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Задача не найдена в указанной ППН."));
    }

    private void requireProgramStatus(ProgramTask task) {
        if (task.getProgram().getStatus() != ProgramStatus.IN_PROGRESS) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Изменять задачи можно только в программе, находящейся в реализации.");
        }
    }

    private void requireMentee(ProgramTask task, User mentee) {
        if (!task.getProgram().getMentorship().getMentee().getId().equals(mentee.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Вы не являетесь наставляемым этой пары.");
        }
    }

    private void requireMentor(ProgramTask task, User mentor) {
        if (!task.getProgram().getMentorship().getMentor().getId().equals(mentor.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Вы не являетесь наставником этой пары.");
        }
    }

    private Map<String, Object> createResultSnapshot(ProgramTask task) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("actualResult", task.getActualResult());
        values.put("executionDescription", task.getExecutionDescription());
        values.put("status", task.getStatus().name());
        values.put("reviewComment", task.getReviewComment());
        return values;
    }

    /**
     * Формирует снимок редактируемых параметров задачи для истории ППН.
     */
    private Map<String, Object> createTaskSnapshot(ProgramTask task) {
        Map<String, Object> values = new LinkedHashMap<>();

        values.put("stageId", task.getStage().getId());
        values.put("stageType", task.getStage().getStageType().name());
        values.put("title", task.getTitle());
        values.put("direction", task.getDirection());
        values.put("description", task.getDescription());
        values.put("goal", task.getGoal());
        values.put("mentorActivity", task.getMentorActivity());
        values.put("menteeActivity", task.getMenteeActivity());
        values.put("startDate", task.getStartDate() == null ? null : task.getStartDate().toString());
        values.put("dueDate", task.getDueDate().toString());
        values.put("expectedResult", task.getExpectedResult());

        values.put("deficits", task.getDeficitLinks()
                .stream()
                .map(link -> {
                    Map<String, Object> deficit = new LinkedHashMap<>();
                    deficit.put("id", link.getDeficit().getId());
                    deficit.put("title", link.getDeficit().getTitle());
                    return deficit;
                })
                .toList());

        return values;
    }

    private Map<String, Object> createStatusSnapshot(ProgramTask task) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("status", task.getStatus().name());
        values.put("reviewComment", task.getReviewComment());
        return values;
    }

    private Map<String, Object> createReviewSnapshot(ProgramTask task) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("status", task.getStatus().name());
        values.put("reviewComment", task.getReviewComment());
        return values;
    }

    private void saveTaskHistory(ProgramTask task, User actor, Map<String, Object> oldValues, Map<String, Object> newValues) {
        ProgramChangeHistory history = new ProgramChangeHistory();
        history.setProgram(task.getProgram());
        history.setEntityType(ProgramChangeEntityType.TASK);
        history.setEntityId(task.getId());
        history.setAction(ProgramChangeAction.UPDATED);
        history.setOldValues(oldValues);
        history.setNewValues(newValues);
        history.setChangedBy(actor);

        historyRepository.save(history);
    }

    /**
     * Проверяет сроки задачи относительно ППН и выбранного этапа.
     */
    private void validateTaskDates(LocalDate startDate, LocalDate dueDate, MentorshipProgram program, ProgramStage stage) {
        if (startDate != null && dueDate.isBefore(startDate)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Срок выполнения задачи не может быть раньше даты её начала.");
        }

        if (dueDate.isBefore(program.getStartDate()) || dueDate.isAfter(program.getEndDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Срок выполнения задачи должен находиться внутри периода ППН.");
        }

        if (startDate != null && (startDate.isBefore(program.getStartDate()) || startDate.isAfter(program.getEndDate()))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Дата начала задачи должна находиться внутри периода ППН.");
        }

        if (stage.getStartDate() != null) {
            if (dueDate.isBefore(stage.getStartDate()) || (startDate != null && startDate.isBefore(stage.getStartDate()))) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Даты задачи не могут выходить за начало периода этапа.");
            }
        }

        if (stage.getEndDate() != null) {
            if (dueDate.isAfter(stage.getEndDate()) || (startDate != null && startDate.isAfter(stage.getEndDate()))) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Даты задачи не могут выходить за окончание периода этапа.");
            }
        }
    }

    /**
     * Записывает создание задачи в общую историю изменений ППН.
     */
    private void saveCreationHistory(ProgramTask task, User mentor) {
        Map<String, Object> values = new LinkedHashMap<>();

        values.put("stageId", task.getStage().getId());
        values.put("title", task.getTitle());
        values.put("direction", task.getDirection());
        values.put("description", task.getDescription());
        values.put("goal", task.getGoal());
        values.put("mentorActivity", task.getMentorActivity());
        values.put("menteeActivity", task.getMenteeActivity());
        values.put("startDate", task.getStartDate() == null ? null : task.getStartDate().toString());
        values.put("dueDate", task.getDueDate().toString());
        values.put("expectedResult", task.getExpectedResult());
        values.put("status", task.getStatus().name());
        values.put("deficits", task.getDeficitLinks()
                        .stream()
                        .map(link -> Map.of(
                                "id", link.getDeficit().getId(),
                                "title", link.getDeficit().getTitle()))
                        .toList());

        ProgramChangeHistory history = new ProgramChangeHistory();
        history.setProgram(task.getProgram());
        history.setEntityType(ProgramChangeEntityType.TASK);
        history.setEntityId(task.getId());
        history.setAction(ProgramChangeAction.CREATED);
        history.setOldValues(null);
        history.setNewValues(values);
        history.setChangedBy(mentor);

        historyRepository.save(history);
    }

    private MentorshipProgram findProgram(Long programId) {
        return programRepository.findById(programId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "ППН не найдена."));
    }

    private void requireProgramParticipant(MentorshipProgram program, User currentUser) {
        boolean isMentor = program.getMentorship().getMentor().getId().equals(currentUser.getId());

        boolean isMentee = program.getMentorship().getMentee().getId().equals(currentUser.getId());

        if (!isMentor && !isMentee) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "У вас нет доступа к этой ППН.");
        }
    }

    /**
     * Формирует ответы для списка задач с пакетной загрузкой мероприятий.
     */
    private List<ProgramTaskResponse> toResponses(List<ProgramTask> tasks) {
        if (tasks.isEmpty()) {
            return List.of();
        }

        List<Long> taskIds = tasks.stream()
                .map(ProgramTask::getId)
                .toList();

        // Одним запросом получаем связи мероприятий со всеми задачами.
        List<ProgramTaskEvent> eventLinks = taskEventRepository.findAllByTask_IdIn(taskIds);

        Map<Long, List<ProgramTaskEvent>> linksByTaskId = new LinkedHashMap<>();

        List<Event> events = new ArrayList<>();

        for (ProgramTaskEvent link : eventLinks) {
            Long taskId = link.getTask().getId();

            linksByTaskId
                    .computeIfAbsent(taskId, ignored -> new ArrayList<>())
                    .add(link);

            events.add(link.getProgramEvent().getEvent());
        }

        // Спикеры и материалы всех найденных мероприятий загружаются пакетно.
        Map<Long, ProgramEventResponse.EventDetailsResponse> eventDetails = eventDetailsMapper.toMap(events);

        return tasks.stream()
                .map(task -> toResponse(task, linksByTaskId.getOrDefault(task.getId(), List.of()), eventDetails))
                .toList();
    }

    /**
     * Формирует ответ для одной задачи.
     *
     * Используется в операциях создания, изменения результата и проверки задачи.
     */
    private ProgramTaskResponse toResponse(ProgramTask task) {
        return toResponses(List.of(task)).get(0);
    }

    /**
     * Формирует DTO задачи на основании уже загруженных связей.
     */
    private ProgramTaskResponse toResponse(ProgramTask task, List<ProgramTaskEvent> eventLinks,
            Map<Long, ProgramEventResponse.EventDetailsResponse> eventDetails) {
        User creator = task.getCreatedBy();

        return new ProgramTaskResponse(
                task.getId(),
                task.getProgram().getId(),
                task.getStage().getId(),
                task.getStage().getStageType(),
                task.getTitle(),
                task.getDirection(),
                task.getDescription(),
                task.getGoal(),
                task.getMentorActivity(),
                task.getMenteeActivity(),
                task.getStartDate(),
                task.getDueDate(),
                task.getExpectedResult(),
                task.getActualResult(),
                task.getExecutionDescription(),
                task.getReviewComment(),
                task.getStatus(),
                creator.getId(),
                buildFullName(creator),
                task.getCreatedAt(),
                task.getUpdatedAt(),
                task.getDeficitLinks()
                        .stream()
                        .map(link -> new ProgramTaskDeficitResponse(
                                link.getDeficit().getId(),
                                link.getDeficit().getTitle(),
                                link.getDeficit().getPriority(),
                                link.getDeficit().getStatus()
                        ))
                        .toList(),
                eventLinks.stream()
                        .map(link -> ProgramTaskEventResponse.from(link,
                                eventDetails.get(link.getProgramEvent().getEvent().getId())))
                        .toList()
        );
    }

    private String normalizeText(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String buildFullName(User user) {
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
}

package org.donriro.nastavnik.program.service;

import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.notification.service.NotificationService;
import org.donriro.nastavnik.notification.status.NotificationType;
import org.donriro.nastavnik.program.dto.request.CreateProgramTaskRequest;
import org.donriro.nastavnik.program.dto.response.ProgramTaskResponse;
import org.donriro.nastavnik.program.entity.MentorshipProgram;
import org.donriro.nastavnik.program.entity.ProgramChangeHistory;
import org.donriro.nastavnik.program.entity.ProgramStage;
import org.donriro.nastavnik.program.entity.ProgramTask;
import org.donriro.nastavnik.program.repository.MentorshipProgramRepository;
import org.donriro.nastavnik.program.repository.ProgramChangeHistoryRepository;
import org.donriro.nastavnik.program.repository.ProgramTaskRepository;
import org.donriro.nastavnik.program.status.ProgramChangeAction;
import org.donriro.nastavnik.program.status.ProgramChangeEntityType;
import org.donriro.nastavnik.program.status.ProgramStatus;
import org.donriro.nastavnik.program.status.ProgramTaskStatus;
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

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProgramTaskService {

    private final ProgramTaskRepository taskRepository;
    private final MentorshipProgramRepository programRepository;
    private final ProgramChangeHistoryRepository historyRepository;
    private final NotificationService notificationService;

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

        ProgramStage stage = program.getStages().stream()
                .filter(item -> item.getId().equals(stageId))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Этап не найден в указанной ППН."));

        validateTaskDates(request, program, stage);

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
     * Возвращает все задачи ППН.
     */
    public List<ProgramTaskResponse> getAll(Long programId) {
        User currentUser = getCurrentUser();

        requireActiveAccount(currentUser);

        MentorshipProgram program = findProgram(programId);

        requireProgramParticipant(program, currentUser);

        return taskRepository
                .findAllByProgram_IdOrderByStage_SortOrderAscDueDateAsc(programId)
                .stream()
                .map(this::toResponse)
                .toList();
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

        return taskRepository
                .findAllByProgram_IdAndStage_IdOrderByDueDateAscCreatedAtAsc(programId, stageId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * Проверяет сроки задачи относительно ППН и её этапа.
     */
    private void validateTaskDates(CreateProgramTaskRequest request, MentorshipProgram program, ProgramStage stage) {
        LocalDate startDate = request.startDate();
        LocalDate dueDate = request.dueDate();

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

    private ProgramTaskResponse toResponse(ProgramTask task) {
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
                task.getStatus(),
                creator.getId(),
                buildFullName(creator),
                task.getCreatedAt(),
                task.getUpdatedAt()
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

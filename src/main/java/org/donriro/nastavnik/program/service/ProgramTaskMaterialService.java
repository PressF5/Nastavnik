package org.donriro.nastavnik.program.service;

import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.notification.service.NotificationService;
import org.donriro.nastavnik.notification.status.NotificationType;
import org.donriro.nastavnik.program.dto.request.SaveProgramTaskMaterialRequest;
import org.donriro.nastavnik.program.dto.response.ProgramTaskMaterialResponse;
import org.donriro.nastavnik.program.entity.MentorshipProgram;
import org.donriro.nastavnik.program.entity.ProgramChangeHistory;
import org.donriro.nastavnik.program.entity.ProgramTask;
import org.donriro.nastavnik.program.entity.ProgramTaskMaterial;
import org.donriro.nastavnik.program.repository.MentorshipProgramRepository;
import org.donriro.nastavnik.program.repository.ProgramChangeHistoryRepository;
import org.donriro.nastavnik.program.repository.ProgramTaskMaterialRepository;
import org.donriro.nastavnik.program.repository.ProgramTaskRepository;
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

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProgramTaskMaterialService {

    private final ProgramTaskRepository taskRepository;
    private final ProgramTaskMaterialRepository materialRepository;
    private final ProgramChangeHistoryRepository historyRepository;
    private final NotificationService notificationService;
    private final MentorshipProgramRepository programRepository;

    /**
     * Возвращает ссылки задачи обоим участникам пары.
     */
    public List<ProgramTaskMaterialResponse> getAll(Long programId, Long taskId) {
        User currentUser = getCurrentUser();
        requireActiveAccount(currentUser);

        ProgramTask task = findTask(programId, taskId);
        requireParticipant(task, currentUser);

        return materialRepository
                .findAllByTask_IdOrderBySortOrderAscIdAsc(taskId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * Добавляет методический материал наставника
     * или результат работы наставляемого.
     */
    @Transactional
    public ProgramTaskMaterialResponse create(Long programId, Long taskId, SaveProgramTaskMaterialRequest request) {
        User actor = getCurrentUser();
        requireActiveAccount(actor);

        // Сначала блокируем ППН, чтобы синхронизировать изменение материалов
        // с операцией завершения программы.
        var program = programRepository.findByIdForUpdate(programId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "ППН не найдена."));

        requireProgramInProgress(program);

        ProgramTask task = findTaskForUpdate(programId, taskId);
        requireEditableTask(task);

        ProgramTaskMaterialType type = resolveMaterialType(actor);
        requireActorIsPairParticipant(task, actor, type);
        validateUrl(request.url());

        ProgramTaskMaterial material = new ProgramTaskMaterial();
        material.setTask(task);
        material.setTitle(request.title().trim());
        material.setUrl(request.url().trim());
        material.setMaterialType(type);
        material.setCreatedBy(actor);
        material.setSortOrder(materialRepository.countByTask_Id(taskId));

        ProgramTaskMaterial saved = materialRepository.save(material);

        saveHistory(saved, actor, ProgramChangeAction.CREATED, null, snapshot(saved));

        notifyOtherParticipant(
                task,
                actor,
                NotificationType.TASK_MATERIAL_ADDED,
                "Добавлена ссылка к задаче",
                actorName(actor) + " добавил(а) материал к задаче: " + task.getTitle(),
                saved.getId()
        );

        return toResponse(saved);
    }

    /**
     * Изменяет только собственную ссылку.
     */
    @Transactional
    public ProgramTaskMaterialResponse update(Long programId, Long taskId, Long materialId, SaveProgramTaskMaterialRequest request) {
        User actor = getCurrentUser();
        requireActiveAccount(actor);

        // Сначала блокируем ППН, чтобы синхронизировать изменение материалов
        // с операцией завершения программы.
        var program = programRepository.findByIdForUpdate(programId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "ППН не найдена."));

        requireProgramInProgress(program);

        ProgramTask task = findTaskForUpdate(programId, taskId);
        requireEditableTask(task);

        ProgramTaskMaterial material = findMaterial(taskId, materialId);
        requireMaterialOwner(material, actor);
        validateUrl(request.url());

        Map<String, Object> oldValues = snapshot(material);

        material.setTitle(request.title().trim());
        material.setUrl(request.url().trim());

        Map<String, Object> newValues = snapshot(material);

        saveHistory(material, actor, ProgramChangeAction.UPDATED, oldValues, newValues);

        notifyOtherParticipant(
                task,
                actor,
                NotificationType.TASK_MATERIAL_UPDATED,
                "Изменена ссылка к задаче",
                actorName(actor) + " изменил(а) материал задачи: " + task.getTitle(),
                material.getId()
        );

        return toResponse(material);
    }

    /**
     * Удаляет только собственную ссылку.
     */
    @Transactional
    public void delete(Long programId, Long taskId, Long materialId) {
        User actor = getCurrentUser();
        requireActiveAccount(actor);

        // Сначала блокируем ППН, чтобы синхронизировать изменение материалов
        // с операцией завершения программы.
        var program = programRepository.findByIdForUpdate(programId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "ППН не найдена."));

        requireProgramInProgress(program);

        ProgramTask task = findTaskForUpdate(programId, taskId);
        requireEditableTask(task);

        ProgramTaskMaterial material = findMaterial(taskId, materialId);
        requireMaterialOwner(material, actor);

        Map<String, Object> oldValues = snapshot(material);

        saveHistory(material, actor, ProgramChangeAction.DELETED, oldValues, null);

        materialRepository.delete(material);

        notifyOtherParticipant(
                task,
                actor,
                NotificationType.TASK_MATERIAL_DELETED,
                "Удалена ссылка из задачи",
                actorName(actor) + " удалил(а) материал задачи: " + task.getTitle(),
                materialId
        );
    }

    private void requireProgramInProgress(MentorshipProgram program) {
        if (program.getStatus() != ProgramStatus.IN_PROGRESS) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Изменять материалы можно только в ППН, находящейся в реализации.");
        }
    }

    private ProgramTask findTask(Long programId, Long taskId) {
        return taskRepository.findByIdAndProgram_Id(taskId, programId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Задача не найдена в указанной ППН."));
    }

    private ProgramTask findTaskForUpdate(Long programId, Long taskId) {
        return taskRepository.findByIdAndProgramIdForUpdate(programId, taskId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Задача не найдена в указанной ППН."));
    }

    private ProgramTaskMaterial findMaterial(Long taskId, Long materialId) {
        return materialRepository.findByIdAndTask_Id(materialId, taskId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Материал не найден в указанной задаче."));
    }

    private void requireEditableTask(ProgramTask task) {
        if (task.getProgram().getStatus() != ProgramStatus.IN_PROGRESS) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Изменять материалы можно только в ППН, находящейся в реализации.");
        }

        ProgramTaskStatus status = task.getStatus();

        if (status != ProgramTaskStatus.PLANNED
                && status != ProgramTaskStatus.IN_PROGRESS
                && status != ProgramTaskStatus.REVISION_REQUIRED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Нельзя изменять материалы после отправки задачи на проверку или её завершения.");
        }
    }

    private ProgramTaskMaterialType resolveMaterialType(User actor) {
        if (actor.getRole().getCode() == RoleCode.MENTOR) {
            return ProgramTaskMaterialType.REFERENCE;
        }

        if (actor.getRole().getCode() == RoleCode.MENTEE) {
            return ProgramTaskMaterialType.WORK_RESULT;
        }

        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Добавлять материалы могут только участники пары.");
    }

    private void requireMaterialOwner(ProgramTaskMaterial material, User actor) {
        if (!material.getCreatedBy().getId().equals(actor.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Изменять или удалять можно только собственные ссылки.");
        }

        ProgramTaskMaterialType expectedType = resolveMaterialType(actor);

        if (material.getMaterialType() != expectedType) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Недостаточно прав для изменения этого типа материала.");
        }

        requireActorIsPairParticipant(material.getTask(), actor, expectedType);
    }

    /**
     * Проверяет, что пользователь является соответствующим участником
     * именно той пары, к которой относится задача.
     */
    private void requireActorIsPairParticipant(ProgramTask task, User actor, ProgramTaskMaterialType type) {
        Long expectedUserId;

        if (type == ProgramTaskMaterialType.REFERENCE) {
            expectedUserId = task.getProgram()
                    .getMentorship()
                    .getMentor()
                    .getId();
        } else {
            expectedUserId = task.getProgram()
                    .getMentorship()
                    .getMentee()
                    .getId();
        }

        if (!expectedUserId.equals(actor.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Вы не являетесь соответствующим участником этой пары наставничества.");
        }
    }

    private void requireParticipant(ProgramTask task, User actor) {
        Long actorId = actor.getId();

        boolean isMentor = task.getProgram()
                .getMentorship()
                .getMentor()
                .getId()
                .equals(actorId);

        boolean isMentee = task.getProgram()
                .getMentorship()
                .getMentee()
                .getId()
                .equals(actorId);

        if (!isMentor && !isMentee) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "У вас нет доступа к материалам этой задачи.");
        }
    }

    private void validateUrl(String value) {
        try {
            URI uri = URI.create(value.trim());

            String scheme = uri.getScheme();

            if (uri.getHost() == null
                    || scheme == null
                    || (!scheme.equalsIgnoreCase("http")
                    && !scheme.equalsIgnoreCase("https"))) {
                throw new IllegalArgumentException();
            }
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Укажите корректную ссылку, начинающуюся с http:// или https://.");
        }
    }

    private Map<String, Object> snapshot(ProgramTaskMaterial material) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("title", material.getTitle());
        values.put("url", material.getUrl());
        values.put("materialType", material.getMaterialType().name());
        values.put("sortOrder", material.getSortOrder());
        return values;
    }

    private void saveHistory(ProgramTaskMaterial material, User actor, ProgramChangeAction action, Map<String, Object> oldValues, Map<String, Object> newValues) {
        ProgramChangeHistory history = new ProgramChangeHistory();
        history.setProgram(material.getTask().getProgram());
        history.setEntityType(ProgramChangeEntityType.TASK_MATERIAL);
        history.setEntityId(material.getId());
        history.setAction(action);
        history.setOldValues(oldValues);
        history.setNewValues(newValues);
        history.setChangedBy(actor);

        historyRepository.save(history);
    }

    private void notifyOtherParticipant(ProgramTask task, User actor, NotificationType type, String title, String message, Long materialId) {
        User mentor = task.getProgram().getMentorship().getMentor();
        User mentee = task.getProgram().getMentorship().getMentee();

        User recipient = actor.getId().equals(mentor.getId()) ? mentee : mentor;

        notificationService.create(
                recipient,
                actor,
                type,
                title,
                message,
                "TASK_MATERIAL",
                materialId
        );
    }

    private ProgramTaskMaterialResponse toResponse(ProgramTaskMaterial material) {
        User creator = material.getCreatedBy();

        return new ProgramTaskMaterialResponse(
                material.getId(),
                material.getTask().getId(),
                material.getTitle(),
                material.getUrl(),
                material.getMaterialType(),
                creator.getId(),
                actorName(creator),
                material.getSortOrder(),
                material.getCreatedAt(),
                material.getUpdatedAt()
        );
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

    private void requireActiveAccount(User user) {
        if (user.isBlocked() || user.getAccountStatus() != AccountStatus.ACCEPTED) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Учётная запись должна быть подтверждена и не заблокирована.");
        }
    }
}

package org.donriro.nastavnik.program.service;

import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.mentorship.entity.AcademicYear;
import org.donriro.nastavnik.mentorship.entity.Mentorship;
import org.donriro.nastavnik.mentorship.repository.MentorshipRepository;
import org.donriro.nastavnik.mentorship.status.MentorshipStatus;
import org.donriro.nastavnik.notification.service.NotificationService;
import org.donriro.nastavnik.notification.status.NotificationType;
import org.donriro.nastavnik.program.dto.request.CompleteMentorshipProgramRequest;
import org.donriro.nastavnik.program.dto.request.CreateMentorshipProgramRequest;
import org.donriro.nastavnik.program.dto.request.ReviewMentorshipProgramRequest;
import org.donriro.nastavnik.program.dto.request.UpdateMentorshipProgramRequest;
import org.donriro.nastavnik.program.dto.response.MentorshipProgramResponse;
import org.donriro.nastavnik.program.dto.response.ProgramApprovalResponse;
import org.donriro.nastavnik.program.dto.response.ProgramChangeHistoryResponse;
import org.donriro.nastavnik.program.dto.response.ProgramStageResponse;
import org.donriro.nastavnik.program.entity.MentorshipProgram;
import org.donriro.nastavnik.program.entity.ProgramApproval;
import org.donriro.nastavnik.program.entity.ProgramChangeHistory;
import org.donriro.nastavnik.program.entity.ProgramStage;
import org.donriro.nastavnik.program.repository.MentorshipProgramRepository;
import org.donriro.nastavnik.program.repository.ProgramApprovalRepository;
import org.donriro.nastavnik.program.repository.ProgramChangeHistoryRepository;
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

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MentorshipProgramService {

    private final MentorshipRepository mentorshipRepository;
    private final MentorshipProgramRepository programRepository;
    private final ProgramChangeHistoryRepository historyRepository;
    private final NotificationService notificationService;
    private final ProgramApprovalRepository approvalRepository;
    private final ProgramTaskRepository taskRepository;

    /**
     * Создаёт ППН для действующей пары наставничества.
     * Одновременно создаёт три обязательных этапа программы.
     */
    @Transactional
    public MentorshipProgramResponse create(Long mentorshipId, CreateMentorshipProgramRequest request) {
        User mentor = getCurrentUser();

        requireRole(mentor, RoleCode.MENTOR);
        requireActiveAccount(mentor);

        // Находим только ту пару, в которой текущий пользователь является наставником.
        Mentorship mentorship = mentorshipRepository
                .findByIdAndMentor_IdForUpdate(mentorshipId, mentor.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Назначение наставничества не найдено."));

        if (mentorship.getStatus() != MentorshipStatus.ACCEPTED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Создать ППН можно только для действующей пары наставничества.");
        }

        // Одна программа на одну пару за учебный год.
        if (programRepository.existsByMentorship_Id(mentorshipId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Для этой пары ППН уже создана.");
        }

        AcademicYear academicYear = mentorship.getAcademicYear();

        validateProgramDates(request, academicYear);

        User curator = mentorship.getCreatedBy();

        if (curator == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Не удалось определить куратора ППН.");
        }

        MentorshipProgram program = new MentorshipProgram();
        program.setMentorship(mentorship);
        program.setTitle(request.title().trim());
        program.setGoal(request.goal().trim());
        program.setStartDate(request.startDate());
        program.setEndDate(request.endDate());
        program.setStatus(ProgramStatus.DRAFT);

        // Куратор — администратор ОО, создавший назначение наставничества.
        program.setCurator(curator);
        program.setCuratorName(buildFullName(curator));

        // Создаём три обязательных этапа.
        program.setStages(createDefaultStages(program));

        MentorshipProgram savedProgram = programRepository.save(program);

        saveHistory(
                savedProgram,
                ProgramChangeEntityType.PROGRAM,
                savedProgram.getId(),
                null,
                createProgramSnapshot(savedProgram),
                mentor,
                ProgramChangeAction.CREATED
        );

        return toResponse(savedProgram);
    }

    @Transactional(readOnly = true)
    public MentorshipProgramResponse getByMentorship(Long mentorshipId) {
        User currentUser = getCurrentUser();

        requireActiveAccount(currentUser);

        if (currentUser.getRole() == null || (currentUser.getRole().getCode() != RoleCode.MENTOR && currentUser.getRole().getCode() != RoleCode.MENTEE)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Недостаточно прав для просмотра ППН.");
        }

        MentorshipProgram program = programRepository.findByMentorship_Id(mentorshipId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "ППН для этого назначения не найдена."));

        Mentorship mentorship = program.getMentorship();

        boolean isMentor = mentorship.getMentor().getId().equals(currentUser.getId());
        boolean isMentee = mentorship.getMentee().getId().equals(currentUser.getId());

        if (!isMentor && !isMentee) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "У вас нет доступа к этой ППН.");
        }

        return toResponse(program);
    }

    /**
     * Наставник утверждает ППН и отправляет её наставляемому
     * на окончательное согласование.
     */
    @Transactional
    public MentorshipProgramResponse submitForMenteeApproval(Long programId) {
        User mentor = getCurrentUser();

        requireRole(mentor, RoleCode.MENTOR);
        requireActiveAccount(mentor);

        MentorshipProgram program = programRepository.findByIdForUpdate(programId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "ППН не найдена."
                ));

        Mentorship mentorship = program.getMentorship();

        if (!mentorship.getMentor().getId().equals(mentor.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Вы не являетесь наставником этой пары."
            );
        }

        if (program.getStatus() != ProgramStatus.DRAFT
                && program.getStatus() != ProgramStatus.REVISION_REQUIRED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Отправить ППН на согласование можно только из черновика или после доработки."
            );
        }

        Map<String, Object> oldValues = createProgramSnapshot(program);

        // Сохраняем решение наставника в журнале согласований.
        ProgramApproval approval = new ProgramApproval();
        approval.setProgram(program);
        approval.setReviewer(mentor);
        approval.setReviewerSide(ProgramApprovalSide.MENTOR);
        approval.setDecision(ProgramApprovalDecision.APPROVED);

        approvalRepository.save(approval);

        program.setStatus(ProgramStatus.PENDING_MENTEE_APPROVAL);

        Map<String, Object> newValues = createProgramSnapshot(program);

        saveHistory(
                program,
                ProgramChangeEntityType.PROGRAM,
                program.getId(),
                oldValues,
                newValues,
                mentor,
                ProgramChangeAction.UPDATED
        );

        notificationService.create(
                mentorship.getMentee(),
                mentor,
                NotificationType.PROGRAM_APPROVAL_REQUIRED,
                "ППН ожидает согласования",
                "Наставник утвердил программу наставничества и отправил её вам на согласование.",
                "PROGRAM",
                program.getId()
        );

        return toResponse(program);
    }

    /**
     * Наставляемый принимает ППН или возвращает её наставнику
     * на доработку.
     */
    @Transactional
    public MentorshipProgramResponse reviewByMentee(Long programId, ReviewMentorshipProgramRequest request) {
        User mentee = getCurrentUser();

        requireRole(mentee, RoleCode.MENTEE);
        requireActiveAccount(mentee);

        MentorshipProgram program = programRepository.findByIdForUpdate(programId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "ППН не найдена."));

        Mentorship mentorship = program.getMentorship();

        if (!mentorship.getMentee().getId().equals(mentee.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Вы не являетесь наставляемым этой пары.");
        }

        if (program.getStatus() != ProgramStatus.PENDING_MENTEE_APPROVAL) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "ППН сейчас не ожидает вашего согласования.");
        }

        String comment = request.comment() == null ? null : request.comment().trim();

        if (request.decision() == ProgramApprovalDecision.REVISION_REQUESTED && (comment == null || comment.isBlank())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "При возврате ППН на доработку необходимо указать комментарий.");
        }

        Map<String, Object> oldValues = createProgramSnapshot(program);

        // Каждое решение сохраняется отдельной записью.
        ProgramApproval approval = new ProgramApproval();
        approval.setProgram(program);
        approval.setReviewer(mentee);
        approval.setReviewerSide(ProgramApprovalSide.MENTEE);
        approval.setDecision(request.decision());
        approval.setComment(comment);

        approvalRepository.save(approval);

        if (request.decision() == ProgramApprovalDecision.APPROVED) {
            program.setStatus(ProgramStatus.IN_PROGRESS);
        } else {
            program.setStatus(ProgramStatus.REVISION_REQUIRED);
        }

        Map<String, Object> newValues = createProgramSnapshot(program);

        saveHistory(
                program,
                ProgramChangeEntityType.PROGRAM,
                program.getId(),
                oldValues,
                newValues,
                mentee,
                ProgramChangeAction.UPDATED
        );

        if (request.decision() == ProgramApprovalDecision.APPROVED) {
            notificationService.create(
                    mentorship.getMentor(),
                    mentee,
                    NotificationType.PROGRAM_APPROVED,
                    "ППН согласована",
                    "Наставляемый согласовал программу наставничества. Теперь можно приступать к её реализации.",
                    "PROGRAM",
                    program.getId()
            );
        } else {
            notificationService.create(
                    mentorship.getMentor(),
                    mentee,
                    NotificationType.PROGRAM_REVISION_REQUIRED,
                    "ППН возвращена на доработку",
                    "Наставляемый вернул программу на доработку. Комментарий: " + comment,
                    "PROGRAM",
                    program.getId()
            );
        }

        return toResponse(program);
    }

    /**
     * Возвращает историю изменений ППН.
     * Доступна только наставнику и наставляемому конкретной пары.
     */
    @Transactional(readOnly = true)
    public List<ProgramChangeHistoryResponse> getHistory(Long programId) {
        User currentUser = getCurrentUser();

        requireActiveAccount(currentUser);

        RoleCode roleCode = currentUser.getRole() != null ? currentUser.getRole().getCode() : null;

        if (roleCode != RoleCode.MENTOR && roleCode != RoleCode.MENTEE) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Недостаточно прав для просмотра истории ППН.");
        }

        MentorshipProgram program = programRepository.findById(programId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "ППН не найдена."
                ));

        Mentorship mentorship = program.getMentorship();

        boolean isMentor = mentorship.getMentor().getId().equals(currentUser.getId());
        boolean isMentee = mentorship.getMentee().getId().equals(currentUser.getId());

        if (!isMentor && !isMentee) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "У вас нет доступа к истории этой ППН."
            );
        }

        return historyRepository
                .findAllByProgram_IdOrderByCreatedAtDesc(programId)
                .stream()
                .map(history -> new ProgramChangeHistoryResponse(
                        history.getId(),
                        history.getEntityType(),
                        history.getEntityId(),
                        history.getAction(),
                        history.getOldValues(),
                        history.getNewValues(),
                        buildFullName(history.getChangedBy()),
                        history.getCreatedAt()
                ))
                .toList();
    }

    /**
     * Обновляет основные данные ППН и содержание трёх этапов.
     */
    @Transactional
    public MentorshipProgramResponse update(Long programId, UpdateMentorshipProgramRequest request) {
        User currentUser = getCurrentUser();

        requireActiveAccount(currentUser);

        if (currentUser.getRole() == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Недостаточно прав для редактирования ППН.");
        }

        RoleCode roleCode = currentUser.getRole().getCode();

        boolean isMentor = roleCode == RoleCode.MENTOR;
        boolean isMentee = roleCode == RoleCode.MENTEE;

        if (!isMentor && !isMentee) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Недостаточно прав для редактирования ППН.");
        }

        MentorshipProgram program = programRepository.findByIdForUpdate(programId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "ППН не найдена."));

        // Сохраняем исходное состояние до внесения изменений.
        Map<String, Object> oldProgramValues = createProgramSnapshot(program);

        Map<Long, Map<String, Object>> oldStageValues = new LinkedHashMap<>();

        for (ProgramStage stage : program.getStages()) {
            oldStageValues.put(stage.getId(), createStageSnapshot(stage));
        }

        Mentorship mentorship = program.getMentorship();

        boolean belongsToMentor = mentorship.getMentor().getId().equals(currentUser.getId());
        boolean belongsToMentee = mentorship.getMentee().getId().equals(currentUser.getId());

        if ((isMentor && !belongsToMentor) || (isMentee && !belongsToMentee)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "У вас нет доступа к редактированию этой ППН.");
        }

        if (program.getStatus() == ProgramStatus.COMPLETED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Завершённую ППН нельзя редактировать.");
        }

        if (program.getStatus() == ProgramStatus.PENDING_MENTEE_APPROVAL) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Редактирование временно недоступно, пока ППН ожидает решения наставляемого.");
        }

        if ((program.getStatus() == ProgramStatus.DRAFT || program.getStatus() == ProgramStatus.REVISION_REQUIRED) && !isMentor) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "На этом этапе редактировать ППН может только наставник.");
        }

        validateProgramDates(request.startDate(), request.endDate(), mentorship.getAcademicYear());

        // Проверяем, что переданы именно существующие три этапа.
        if (request.stages().size() != program.getStages().size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Необходимо передать все этапы программы.");
        }

        Set<Long> updatedStageIds = new HashSet<>();

        for (UpdateMentorshipProgramRequest.StageUpdate stageRequest : request.stages()) {

            if (!updatedStageIds.add(stageRequest.id())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Этап программы передан повторно.");
            }

            ProgramStage stage = program.getStages().stream()
                    .filter(item -> item.getId().equals(stageRequest.id()))
                    .findFirst()
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Передан неизвестный этап программы."));

            validateStageDates(stageRequest.startDate(), stageRequest.endDate(), request.startDate(), request.endDate());

            stage.setTitle(stageRequest.title().trim());
            stage.setDescription(stageRequest.description());
            stage.setDirections(stageRequest.directions());
            stage.setMentorActivities(stageRequest.mentorActivities());
            stage.setMenteeActivities(stageRequest.menteeActivities());
            stage.setStartDate(stageRequest.startDate());
            stage.setEndDate(stageRequest.endDate());
            stage.setExpectedResults(stageRequest.expectedResults());
        }

        program.setTitle(request.title().trim());
        program.setGoal(request.goal().trim());
        program.setStartDate(request.startDate());
        program.setEndDate(request.endDate());

        // Записываем изменения программы.
        // Определяем, были ли фактические изменения.
        boolean hasChanges = false;

        // Записываем изменения основных данных программы.
        Map<String, Object> newProgramValues = createProgramSnapshot(program);

        if (!Objects.equals(oldProgramValues, newProgramValues)) {
            saveHistory(
                    program,
                    ProgramChangeEntityType.PROGRAM,
                    program.getId(),
                    oldProgramValues,
                    newProgramValues,
                    currentUser,
                    ProgramChangeAction.UPDATED
            );

            hasChanges = true;
        }

        // Записываем изменения каждого этапа отдельно.
        for (ProgramStage stage : program.getStages()) {
            Map<String, Object> oldValues = oldStageValues.get(stage.getId());
            Map<String, Object> newValues = createStageSnapshot(stage);

            if (!Objects.equals(oldValues, newValues)) {
                saveHistory(
                        program,
                        ProgramChangeEntityType.STAGE,
                        stage.getId(),
                        oldValues,
                        newValues,
                        currentUser,
                        ProgramChangeAction.UPDATED
                );

                hasChanges = true;
            }
        }

        // Уведомляем второго участника только при реальных изменениях
        // уже согласованной программы.
        if (hasChanges && program.getStatus() == ProgramStatus.IN_PROGRESS) {
            User recipient = isMentor
                    ? mentorship.getMentee()
                    : mentorship.getMentor();

            String message = isMentor
                    ? "Наставник внёс изменения в программу наставничества."
                    : "Наставляемый внёс изменения в программу наставничества.";

            notificationService.create(
                    recipient,
                    currentUser,
                    NotificationType.PROGRAM_UPDATED,
                    "Изменения в программе наставничества",
                    message,
                    "PROGRAM",
                    program.getId()
            );
        }

        return toResponse(program);
    }

    /**
     * Завершает ППН.
     *
     * Успешное завершение возможно только после выполнения всех задач
     * и заполнения наставником итогового заключения.
     *
     * Досрочное завершение требует обязательной причины.
     */
    @Transactional
    public MentorshipProgramResponse complete(Long programId, CompleteMentorshipProgramRequest request) {
        User mentor = getCurrentUser();

        requireRole(mentor, RoleCode.MENTOR);
        requireActiveAccount(mentor);

        MentorshipProgram program = programRepository.findByIdForUpdate(programId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "ППН не найдена."));

        Mentorship mentorship = program.getMentorship();

        if (!mentorship.getMentor().getId().equals(mentor.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Только наставник этой пары может завершить ППН.");
        }

        if (program.getStatus() != ProgramStatus.IN_PROGRESS) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Завершить можно только ППН, находящуюся в реализации.");
        }

        String finalConclusion = normalizeText(request.finalConclusion());
        String completionReason = normalizeText(request.completionReason());

        if (request.completionType() == ProgramCompletionType.SUCCESSFUL) {

            if (finalConclusion == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Для успешного завершения необходимо заполнить итоговое заключение наставника.");
            }

            long totalTasks = taskRepository.countByProgram_Id(programId);

            long completedTasks = taskRepository.countByProgram_IdAndStatus(programId, ProgramTaskStatus.COMPLETED);

            if (totalTasks != completedTasks) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Нельзя успешно завершить ППН: не все задачи выполнены и подтверждены наставником.");
            }

            // Для успешного завершения причина досрочного завершения не нужна.
            completionReason = null;

        } else if (request.completionType() == ProgramCompletionType.EARLY_TERMINATION) {

            if (completionReason == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Для досрочного завершения необходимо указать причину.");
            }
        }

        Map<String, Object> oldValues = createProgramSnapshot(program);

        program.setStatus(ProgramStatus.COMPLETED);
        program.setCompletedAt(Instant.now());
        program.setCompletionType(request.completionType());
        program.setCompletionReason(completionReason);
        program.setFinalConclusion(finalConclusion);

        Map<String, Object> newValues = createProgramSnapshot(program);

        saveHistory(
                program,
                ProgramChangeEntityType.PROGRAM,
                program.getId(),
                oldValues,
                newValues,
                mentor,
                ProgramChangeAction.UPDATED
        );

        notificationService.create(
                mentorship.getMentee(),
                mentor,
                NotificationType.PROGRAM_COMPLETED,
                "Программа наставничества завершена",
                request.completionType() == ProgramCompletionType.SUCCESSFUL
                        ? "Наставник успешно завершил программу наставничества."
                        : "Наставник досрочно завершил программу наставничества. Причина: "
                        + completionReason,
                "PROGRAM",
                program.getId()
        );

        return toResponse(program);
    }

    /**
     * Возвращает историю согласований ППН.
     *
     * Доступна только наставнику и наставляемому конкретной пары.
     */
    @Transactional(readOnly = true)
    public List<ProgramApprovalResponse> getApprovals(Long programId) {
        User currentUser = getCurrentUser();

        requireActiveAccount(currentUser);

        MentorshipProgram program = programRepository.findById(programId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "ППН не найдена."));

        Mentorship mentorship = program.getMentorship();

        boolean isMentor = mentorship.getMentor().getId().equals(currentUser.getId());
        boolean isMentee = mentorship.getMentee().getId().equals(currentUser.getId());

        if (!isMentor && !isMentee) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "У вас нет доступа к истории согласований этой ППН.");
        }

        return approvalRepository
                .findAllByProgram_IdOrderByCreatedAtAsc(programId)
                .stream()
                .map(approval -> new ProgramApprovalResponse(
                        approval.getId(),
                        programId,
                        approval.getReviewer().getId(),
                        buildFullName(approval.getReviewer()),
                        approval.getReviewerSide(),
                        approval.getDecision(),
                        approval.getComment(),
                        approval.getCreatedAt()
                ))
                .toList();
    }

    /**
     * Нормализует текстовые значения.
     */
    private String normalizeText(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /**
     * Формирует снимок основных полей ППН.
     */
    private Map<String, Object> createProgramSnapshot(MentorshipProgram program) {
        Map<String, Object> values = new LinkedHashMap<>();

        values.put("title", program.getTitle());
        values.put("goal", program.getGoal());
        values.put("status", program.getStatus().name());
        values.put("startDate", program.getStartDate() == null ? null : program.getStartDate().toString());
        values.put("endDate", program.getEndDate() == null ? null : program.getEndDate().toString());
        values.put("completionType", program.getCompletionType() == null ? null : program.getCompletionType().name());
        values.put("completionReason", program.getCompletionReason());
        values.put("finalConclusion", program.getFinalConclusion());
        values.put("completedAt", program.getCompletedAt() == null ? null : program.getCompletedAt().toString());

        return values;
    }

    /**
     * Формирует снимок полей этапа.
     */
    private Map<String, Object> createStageSnapshot(ProgramStage stage) {
        Map<String, Object> values = new LinkedHashMap<>();

        values.put("title", stage.getTitle());
        values.put("description", stage.getDescription());
        values.put("directions", stage.getDirections());
        values.put("mentorActivities", stage.getMentorActivities());
        values.put("menteeActivities", stage.getMenteeActivities());
        values.put("startDate", stage.getStartDate() == null ? null : stage.getStartDate().toString());
        values.put("endDate", stage.getEndDate() == null ? null : stage.getEndDate().toString());
        values.put("expectedResults", stage.getExpectedResults());

        return values;
    }

    /**
     * Сохраняет запись об изменении ППН или её этапа.
     */
    private void saveHistory(
            MentorshipProgram program,
            ProgramChangeEntityType entityType,
            Long entityId,
            Map<String, Object> oldValues,
            Map<String, Object> newValues,
            User changedBy,
            ProgramChangeAction action
    ) {
        ProgramChangeHistory history = new ProgramChangeHistory();

        history.setProgram(program);
        history.setEntityType(entityType);
        history.setEntityId(entityId);
        history.setAction(action);
        history.setOldValues(oldValues);
        history.setNewValues(newValues);
        history.setChangedBy(changedBy);

        historyRepository.save(history);
    }

    /**
     * Проверяет период ППН относительно учебного года.
     */
    private void validateProgramDates(LocalDate startDate, LocalDate endDate, AcademicYear academicYear) {
        LocalDate academicYearEnd = academicYear.getActualEndDate() != null
                ? academicYear.getActualEndDate()
                : academicYear.getEndDate();

        if (endDate.isBefore(startDate)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Дата окончания ППН не может быть раньше даты начала.");
        }

        if (startDate.isBefore(academicYear.getStartDate()) || endDate.isAfter(academicYearEnd)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Период ППН должен находиться внутри периода учебного года.");
        }
    }

    /**
     * Проверяет период этапа относительно периода ППН.
     */
    private void validateStageDates(LocalDate startDate, LocalDate endDate, LocalDate programStartDate, LocalDate programEndDate) {
        if ((startDate == null) != (endDate == null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Для этапа необходимо указать обе даты или оставить обе даты пустыми.");
        }

        if (startDate == null) {
            return;
        }

        if (endDate.isBefore(startDate)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Дата окончания этапа не может быть раньше даты начала.");
        }

        if (startDate.isBefore(programStartDate) || endDate.isAfter(programEndDate)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Период этапа должен находиться внутри периода ППН.");
        }
    }

    /**
     * Создаёт стандартную структуру из трёх этапов.
     */
    private List<ProgramStage> createDefaultStages(MentorshipProgram program) {

        List<ProgramStage> stages = new ArrayList<>();
        stages.add(createStage(program, ProgramStageType.ADAPTATION, "Адаптационный этап", 1));
        stages.add(createStage(program, ProgramStageType.MAIN, "Основной этап", 2));
        stages.add(createStage(program, ProgramStageType.CONTROL_EVALUATION, "Контрольно-оценочный этап", 3));

        return stages;
    }

    private ProgramStage createStage(MentorshipProgram program, ProgramStageType stageType, String title, int sortOrder) {
        ProgramStage stage = new ProgramStage();
        stage.setProgram(program);
        stage.setStageType(stageType);
        stage.setTitle(title);
        stage.setSortOrder(sortOrder);

        return stage;
    }

    /**
     * Проверяет, что период ППН находится внутри периода учебного года.
     */
    private void validateProgramDates(CreateMentorshipProgramRequest request, AcademicYear academicYear) {
        validateProgramDates(request.startDate(), request.endDate(), academicYear);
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

    private String buildFullName(User user) {
        return String.join(" ", user.getLastName(), user.getFirstName(), user.getMiddleName() == null ? "" : user.getMiddleName())
                .trim()
                .replaceAll("\\s+", " ");
    }

    private MentorshipProgramResponse toResponse(MentorshipProgram program) {
        return new MentorshipProgramResponse(
                program.getId(),
                program.getMentorship().getId(),
                program.getTitle(),
                program.getGoal(),
                program.getStartDate(),
                program.getEndDate(),
                program.getStatus(),
                program.getCuratorName(),
                program.getCreatedAt(),
                program.getUpdatedAt(),
                program.getStages().stream()
                        .map(stage -> new ProgramStageResponse(
                                stage.getId(),
                                stage.getStageType(),
                                stage.getTitle(),
                                stage.getDescription(),
                                stage.getDirections(),
                                stage.getMentorActivities(),
                                stage.getMenteeActivities(),
                                stage.getStartDate(),
                                stage.getEndDate(),
                                stage.getExpectedResults(),
                                stage.getSortOrder()
                        ))
                        .toList(),
                program.getCompletionType(),
                program.getCompletionReason(),
                program.getFinalConclusion(),
                program.getCompletedAt()
        );
    }
}
package org.donriro.nastavnik.program.service;

import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.notification.service.NotificationService;
import org.donriro.nastavnik.notification.status.NotificationType;
import org.donriro.nastavnik.program.dto.request.ReviewProfessionalDeficitRequest;
import org.donriro.nastavnik.program.dto.request.SaveProfessionalDeficitRequest;
import org.donriro.nastavnik.program.dto.response.ProfessionalDeficitResponse;
import org.donriro.nastavnik.program.dto.response.ProfessionalDeficitReviewResponse;
import org.donriro.nastavnik.program.entity.MentorshipProgram;
import org.donriro.nastavnik.program.entity.ProgramChangeHistory;
import org.donriro.nastavnik.program.entity.ProfessionalDeficit;
import org.donriro.nastavnik.program.entity.ProfessionalDeficitReview;
import org.donriro.nastavnik.program.repository.MentorshipProgramRepository;
import org.donriro.nastavnik.program.repository.ProgramChangeHistoryRepository;
import org.donriro.nastavnik.program.repository.ProfessionalDeficitRepository;
import org.donriro.nastavnik.program.repository.ProfessionalDeficitReviewRepository;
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

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProfessionalDeficitService {

    private final MentorshipProgramRepository programRepository;
    private final ProfessionalDeficitRepository deficitRepository;
    private final ProfessionalDeficitReviewRepository reviewRepository;
    private final ProgramChangeHistoryRepository historyRepository;
    private final NotificationService notificationService;

    /**
     * Возвращает профессиональные дефициты ППН.
     */
    public List<ProfessionalDeficitResponse> getAll(Long programId) {
        User actor = getCurrentUser();
        requireActiveAccount(actor);

        MentorshipProgram program = findProgram(programId);
        requireParticipant(program, actor);

        return deficitRepository
                .findAllByProgram_IdOrderByCreatedAtAsc(programId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * Создаёт профессиональный дефицит.
     *
     * Наставник создаёт сразу согласованный дефицит.
     * Дефицит наставляемого требует согласования наставника.
     */
    @Transactional
    public ProfessionalDeficitResponse create(Long programId, SaveProfessionalDeficitRequest request) {
        User actor = getCurrentUser();
        requireActiveAccount(actor);

        MentorshipProgram program = findProgramForUpdate(programId);
        requireEditableProgram(program);
        requireParticipant(program, actor);

        ProfessionalDeficit deficit = new ProfessionalDeficit();
        deficit.setProgram(program);
        deficit.setTitle(request.title().trim());
        deficit.setDescription(request.description().trim());
        deficit.setDiagnosticResult(request.diagnosticResult().trim());
        deficit.setTargetResult(request.targetResult().trim());
        deficit.setPriority(request.priority());
        deficit.setCreatedBy(actor);

        if (isMentor(actor)) {
            deficit.setStatus(ProfessionalDeficitStatus.APPROVED);
        } else {
            deficit.setStatus(ProfessionalDeficitStatus.PENDING_REVIEW);
        }

        ProfessionalDeficit saved = deficitRepository.save(deficit);

        saveHistory(saved, actor, ProgramChangeAction.CREATED, null, snapshot(saved));

        if (isMentor(actor)) {
            notifyOtherParticipant(
                    program,
                    actor,
                    NotificationType.DEFICIT_CREATED,
                    "Добавлен профессиональный дефицит",
                    "Наставник добавил профессиональный дефицит: " + saved.getTitle(),
                    saved.getId()
            );
        } else {
            notifyOtherParticipant(
                    program,
                    actor,
                    NotificationType.DEFICIT_REVIEW_REQUIRED,
                    "Требуется согласование профессионального дефицита",
                    "Наставляемый добавил профессиональный дефицит: " + saved.getTitle(),
                    saved.getId()
            );
        }

        return toResponse(saved);
    }

    /**
     * Изменяет профессиональный дефицит.
     *
     * Изменения наставляемого требуют повторного согласования.
     * Изменения наставника считаются согласованными.
     */
    @Transactional
    public ProfessionalDeficitResponse update(Long programId, Long deficitId, SaveProfessionalDeficitRequest request) {
        User actor = getCurrentUser();
        requireActiveAccount(actor);

        MentorshipProgram program = findProgramForUpdate(programId);
        requireEditableProgram(program);
        requireParticipant(program, actor);

        ProfessionalDeficit deficit = findDeficit(programId, deficitId);

        if (deficit.getStatus() == ProfessionalDeficitStatus.REJECTED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Отклонённый профессиональный дефицит нельзя редактировать. Создайте новый.");
        }

        Map<String, Object> oldValues = snapshot(deficit);

        deficit.setTitle(request.title().trim());
        deficit.setDescription(request.description().trim());
        deficit.setDiagnosticResult(request.diagnosticResult().trim());
        deficit.setTargetResult(request.targetResult().trim());
        deficit.setPriority(request.priority());

        if (isMentor(actor)) {
            deficit.setStatus(ProfessionalDeficitStatus.APPROVED);
        } else {
            deficit.setStatus(ProfessionalDeficitStatus.PENDING_REVIEW);
        }

        Map<String, Object> newValues = snapshot(deficit);

        saveHistory(deficit, actor, ProgramChangeAction.UPDATED, oldValues, newValues);

        if (isMentor(actor)) {
            notifyOtherParticipant(
                    program,
                    actor,
                    NotificationType.DEFICIT_UPDATED,
                    "Изменён профессиональный дефицит",
                    "Наставник изменил профессиональный дефицит: " + deficit.getTitle(),
                    deficit.getId()
            );
        } else {
            notifyOtherParticipant(
                    program,
                    actor,
                    NotificationType.DEFICIT_REVIEW_REQUIRED,
                    "Требуется повторное согласование дефицита",
                    "Наставляемый изменил профессиональный дефицит: " + deficit.getTitle(),
                    deficit.getId()
            );
        }

        return toResponse(deficit);
    }

    /**
     * Возвращает историю решений наставника по дефициту.
     */
    public List<ProfessionalDeficitReviewResponse> getReviews(Long programId, Long deficitId) {
        User actor = getCurrentUser();
        requireActiveAccount(actor);

        MentorshipProgram program = findProgram(programId);
        requireParticipant(program, actor);

        ProfessionalDeficit deficit = findDeficit(programId, deficitId);

        return reviewRepository
                .findAllByDeficit_IdOrderByCreatedAtDesc(deficit.getId())
                .stream()
                .map(this::toReviewResponse)
                .toList();
    }

    /**
     * Наставник согласовывает дефицит,
     * возвращает его на доработку или отклоняет.
     */
    @Transactional
    public ProfessionalDeficitResponse review(Long programId, Long deficitId, ReviewProfessionalDeficitRequest request) {
        User mentor = getCurrentUser();
        requireActiveAccount(mentor);
        requireRole(mentor, RoleCode.MENTOR);

        MentorshipProgram program = findProgramForUpdate(programId);
        requireEditableProgram(program);

        if (!program.getMentorship().getMentor().getId().equals(mentor.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Вы не являетесь наставником этой пары.");
        }

        ProfessionalDeficit deficit = findDeficit(programId, deficitId);

        if (deficit.getStatus() != ProfessionalDeficitStatus.PENDING_REVIEW) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "На согласование можно отправить только ожидающий проверки дефицит.");
        }

        String comment = normalizeComment(request.comment());

        if ((request.decision() == ProfessionalDeficitReviewDecision.REVISION_REQUESTED
                || request.decision() == ProfessionalDeficitReviewDecision.REJECTED) && comment == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "При возврате на доработку или отклонении необходимо указать комментарий.");
        }

        Map<String, Object> oldValues = snapshot(deficit);

        ProfessionalDeficitReview review = new ProfessionalDeficitReview();
        review.setDeficit(deficit);
        review.setReviewer(mentor);
        review.setDecision(request.decision());
        review.setComment(comment);

        reviewRepository.save(review);

        switch (request.decision()) {
            case APPROVED -> deficit.setStatus(ProfessionalDeficitStatus.APPROVED);
            case REVISION_REQUESTED -> deficit.setStatus(ProfessionalDeficitStatus.REVISION_REQUIRED);
            case REJECTED -> deficit.setStatus(ProfessionalDeficitStatus.REJECTED);
        }

        saveHistory(deficit, mentor, ProgramChangeAction.UPDATED, oldValues, snapshot(deficit));

        NotificationType notificationType = switch (request.decision()) {
            case APPROVED -> NotificationType.DEFICIT_APPROVED;
            case REVISION_REQUESTED -> NotificationType.DEFICIT_REVISION_REQUIRED;
            case REJECTED -> NotificationType.DEFICIT_REJECTED;
        };

        String title = switch (request.decision()) {
            case APPROVED -> "Профессиональный дефицит согласован";
            case REVISION_REQUESTED -> "Профессиональный дефицит возвращён на доработку";
            case REJECTED -> "Профессиональный дефицит отклонён";
        };

        String message = switch (request.decision()) {
            case APPROVED -> "Наставник согласовал профессиональный дефицит: " + deficit.getTitle();
            case REVISION_REQUESTED -> "Наставник вернул профессиональный дефицит на доработку. Комментарий: " + comment;
            case REJECTED -> "Наставник отклонил профессиональный дефицит. Комментарий: " + comment;
        };

        notifyOtherParticipant(program, mentor, notificationType, title, message, deficit.getId());

        return toResponse(deficit);
    }

    private MentorshipProgram findProgram(Long programId) {
        return programRepository.findById(programId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "ППН не найдена."));
    }

    private MentorshipProgram findProgramForUpdate(Long programId) {
        return programRepository.findByIdForUpdate(programId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "ППН не найдена."));
    }

    private ProfessionalDeficit findDeficit(Long programId, Long deficitId) {
        return deficitRepository.findByIdAndProgram_Id(deficitId, programId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Профессиональный дефицит не найден в указанной ППН."));
    }

    /**
     * Разрешаем изменение дефицитов при составлении ППН,
     * после возврата на доработку и во время реализации.
     */
    private void requireEditableProgram(MentorshipProgram program) {
        ProgramStatus status = program.getStatus();

        if (status != ProgramStatus.DRAFT
                && status != ProgramStatus.REVISION_REQUIRED
                && status != ProgramStatus.IN_PROGRESS) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Изменять профессиональные дефициты в текущем статусе ППН нельзя.");
        }
    }

    private void requireParticipant(MentorshipProgram program, User actor) {
        Long actorId = actor.getId();

        boolean isMentor = program.getMentorship().getMentor().getId().equals(actorId);

        boolean isMentee = program.getMentorship().getMentee().getId().equals(actorId);

        if (!isMentor && !isMentee) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "У вас нет доступа к этой ППН.");
        }
    }

    private boolean isMentor(User user) {
        return user.getRole() != null && user.getRole().getCode() == RoleCode.MENTOR;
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

    private void saveHistory(ProfessionalDeficit deficit, User actor, ProgramChangeAction action, Map<String, Object> oldValues, Map<String, Object> newValues) {
        ProgramChangeHistory history = new ProgramChangeHistory();
        history.setProgram(deficit.getProgram());
        history.setEntityType(ProgramChangeEntityType.DEFICIT);
        history.setEntityId(deficit.getId());
        history.setAction(action);
        history.setOldValues(oldValues);
        history.setNewValues(newValues);
        history.setChangedBy(actor);

        historyRepository.save(history);
    }

    private Map<String, Object> snapshot(ProfessionalDeficit deficit) {
        Map<String, Object> values = new LinkedHashMap<>();

        values.put("title", deficit.getTitle());
        values.put("description", deficit.getDescription());
        values.put("diagnosticResult", deficit.getDiagnosticResult());
        values.put("targetResult", deficit.getTargetResult());
        values.put("priority", deficit.getPriority());
        values.put("status", deficit.getStatus().name());

        return values;
    }

    private void notifyOtherParticipant(
            MentorshipProgram program,
            User actor,
            NotificationType type,
            String title,
            String message,
            Long deficitId) {

        User mentor = program.getMentorship().getMentor();
        User mentee = program.getMentorship().getMentee();

        User recipient = actor.getId().equals(mentor.getId()) ? mentee : mentor;

        notificationService.create(
                recipient,
                actor,
                type,
                title,
                message,
                "DEFICIT",
                deficitId
        );
    }

    private ProfessionalDeficitResponse toResponse(ProfessionalDeficit deficit) {
        User creator = deficit.getCreatedBy();

        return new ProfessionalDeficitResponse(
                deficit.getId(),
                deficit.getProgram().getId(),
                deficit.getTitle(),
                deficit.getDescription(),
                deficit.getDiagnosticResult(),
                deficit.getTargetResult(),
                deficit.getPriority(),
                deficit.getStatus(),
                creator.getId(),
                buildFullName(creator),
                deficit.getCreatedAt(),
                deficit.getUpdatedAt()
        );
    }

    private ProfessionalDeficitReviewResponse toReviewResponse(ProfessionalDeficitReview review) {
        User reviewer = review.getReviewer();

        return new ProfessionalDeficitReviewResponse(
                review.getId(),
                review.getDeficit().getId(),
                review.getDecision(),
                review.getComment(),
                reviewer.getId(),
                buildFullName(reviewer),
                review.getCreatedAt()
        );
    }

    private String normalizeComment(String comment) {
        return comment == null || comment.isBlank() ? null : comment.trim();
    }

    private String buildFullName(User user) {
        return String.join(
                " ",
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
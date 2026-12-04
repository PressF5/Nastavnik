package org.donriro.nastavnik.program.service;

import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.notification.service.NotificationService;
import org.donriro.nastavnik.notification.status.NotificationType;
import org.donriro.nastavnik.program.dto.request.ReviewMentorshipProgramRequest;
import org.donriro.nastavnik.program.entity.MentorshipProgram;
import org.donriro.nastavnik.program.entity.ProgramApproval;
import org.donriro.nastavnik.program.repository.MentorshipProgramRepository;
import org.donriro.nastavnik.program.repository.ProfessionalDeficitRepository;
import org.donriro.nastavnik.program.repository.ProgramApprovalRepository;
import org.donriro.nastavnik.program.status.ProfessionalDeficitStatus;
import org.donriro.nastavnik.program.status.ProgramApprovalDecision;
import org.donriro.nastavnik.program.status.ProgramApprovalSide;
import org.donriro.nastavnik.program.status.ProgramStatus;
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

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MentorshipProgramApprovalService {

    private final MentorshipProgramRepository programRepository;
    private final ProgramApprovalRepository approvalRepository;
    private final NotificationService notificationService;
    private final ProfessionalDeficitRepository deficitRepository;

    /**
     * Наставник отправляет новую или исправленную ППН
     * на утверждение наставляемому.
     */
    @Transactional
    public void submitForMenteeApproval(Long programId) {
        User mentor = getCurrentUser();

        requireRole(mentor, RoleCode.MENTOR);
        requireActiveAccount(mentor);

        MentorshipProgram program = findProgramForUpdate(programId);

        if (!program.getMentorship().getMentor().getId().equals(mentor.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Вы не являетесь наставником этой пары.");
        }

        if (program.getStatus() != ProgramStatus.DRAFT && program.getStatus() != ProgramStatus.REVISION_REQUIRED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Отправить ППН на утверждение можно только из статуса черновика или после возврата на доработку.");
        }

        boolean hasUnreviewedDeficits = deficitRepository.existsByProgram_IdAndStatusIn(
                programId,
                List.of(ProfessionalDeficitStatus.PENDING_REVIEW, ProfessionalDeficitStatus.REVISION_REQUIRED));

        if (hasUnreviewedDeficits) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Перед отправкой ППН на согласование необходимо рассмотреть все профессиональные дефициты.");
        }

        // Фиксируем решение наставника в журнале.
        saveApproval(program, mentor, ProgramApprovalSide.MENTOR, ProgramApprovalDecision.APPROVED, null);

        program.setStatus(ProgramStatus.PENDING_MENTEE_APPROVAL);

        // Уведомляем наставляемого о необходимости согласовать ППН.
        notificationService.create(
                program.getMentorship().getMentee(),
                mentor,
                NotificationType.PROGRAM_APPROVAL_REQUIRED,
                "Требуется согласование ППН",
                "Наставник отправил вам программу наставничества на согласование.",
                "PROGRAM",
                program.getId()
        );
    }

    /**
     * Наставляемый утверждает ППН или возвращает её наставнику
     * на доработку.
     */
    @Transactional
    public void reviewByMentee(Long programId, ReviewMentorshipProgramRequest request) {
        User mentee = getCurrentUser();

        requireRole(mentee, RoleCode.MENTEE);
        requireActiveAccount(mentee);

        MentorshipProgram program = findProgramForUpdate(programId);

        if (!program.getMentorship().getMentee().getId().equals(mentee.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Вы не являетесь наставляемым этой пары.");
        }

        if (program.getStatus() != ProgramStatus.PENDING_MENTEE_APPROVAL) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "ППН сейчас не ожидает утверждения наставляемым.");
        }

        String comment = normalizeComment(request.comment());

        if (request.decision() == ProgramApprovalDecision.REVISION_REQUESTED && comment == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "При возврате ППН на доработку необходимо указать комментарий.");
        }

        saveApproval(program, mentee, ProgramApprovalSide.MENTEE, request.decision(), comment);

        if (request.decision() == ProgramApprovalDecision.APPROVED) {
            program.setStatus(ProgramStatus.IN_PROGRESS);

            // Уведомляем наставника об утверждении ППН.
            notificationService.create(
                    program.getMentorship().getMentor(),
                    mentee,
                    NotificationType.PROGRAM_APPROVED,
                    "ППН согласована",
                    "Наставляемый согласовал программу наставничества. Можно приступать к её реализации.",
                    "PROGRAM",
                    program.getId()
            );
        } else {
            program.setStatus(ProgramStatus.REVISION_REQUIRED);

            // Уведомляем наставника о возврате ППН на доработку.
            notificationService.create(
                    program.getMentorship().getMentor(),
                    mentee,
                    NotificationType.PROGRAM_REVISION_REQUIRED,
                    "ППН возвращена на доработку",
                    "Наставляемый вернул программу на доработку. Комментарий: " + comment,
                    "PROGRAM",
                    program.getId()
            );
        }
    }

    private MentorshipProgram findProgramForUpdate(Long programId) {
        return programRepository.findByIdForUpdate(programId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "ППН не найдена."));
    }

    private void saveApproval(MentorshipProgram program, User reviewer, ProgramApprovalSide side, ProgramApprovalDecision decision, String comment) {
        ProgramApproval approval = new ProgramApproval();
        approval.setProgram(program);
        approval.setReviewer(reviewer);
        approval.setReviewerSide(side);
        approval.setDecision(decision);
        approval.setComment(comment);

        approvalRepository.save(approval);
    }

    private String normalizeComment(String comment) {
        if (comment == null || comment.isBlank()) {
            return null;
        }

        return comment.trim();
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
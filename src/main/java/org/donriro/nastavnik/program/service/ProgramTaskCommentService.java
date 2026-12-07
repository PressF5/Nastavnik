package org.donriro.nastavnik.program.service;

import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.notification.service.NotificationService;
import org.donriro.nastavnik.notification.status.NotificationType;
import org.donriro.nastavnik.program.dto.request.CreateProgramTaskCommentRequest;
import org.donriro.nastavnik.program.dto.response.ProgramTaskCommentResponse;
import org.donriro.nastavnik.program.entity.MentorshipProgram;
import org.donriro.nastavnik.program.entity.ProgramTask;
import org.donriro.nastavnik.program.entity.ProgramTaskComment;
import org.donriro.nastavnik.program.repository.MentorshipProgramRepository;
import org.donriro.nastavnik.program.repository.ProgramTaskCommentRepository;
import org.donriro.nastavnik.program.repository.ProgramTaskRepository;
import org.donriro.nastavnik.program.status.ProgramStatus;
import org.donriro.nastavnik.security.principal.CustomUserDetails;
import org.donriro.nastavnik.user.entity.User;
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
public class ProgramTaskCommentService {

    private final ProgramTaskCommentRepository commentRepository;
    private final ProgramTaskRepository taskRepository;
    private final MentorshipProgramRepository programRepository;
    private final NotificationService notificationService;

    /**
     * Возвращает комментарии задачи.
     *
     * История доступна обоим участникам пары,
     * в том числе после завершения задачи и ППН.
     */
    public List<ProgramTaskCommentResponse> getAll(Long programId, Long taskId) {
        User currentUser = getCurrentUser();

        requireActiveAccount(currentUser);

        MentorshipProgram program = programRepository.findById(programId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "ППН не найдена."));

        requireParticipant(program, currentUser);

        ProgramTask task = taskRepository.findByIdAndProgram_Id(taskId, programId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Задача не найдена в указанной ППН."));

        return commentRepository
                .findAllByTask_IdOrderByCreatedAtAsc(task.getId())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * Добавляет комментарий к задаче.
     *
     * Комментировать можно даже завершённую задачу,
     * но нельзя комментировать задачи завершённой ППН.
     */
    @Transactional
    public ProgramTaskCommentResponse create(Long programId, Long taskId, CreateProgramTaskCommentRequest request) {
        User author = getCurrentUser();

        requireActiveAccount(author);

        // Блокируем ППН, чтобы синхронизировать добавление комментария
        // с операцией завершения программы.
        MentorshipProgram program = programRepository.findByIdForUpdate(programId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "ППН не найдена."));

        requireParticipant(program, author);

        if (program.getStatus() == ProgramStatus.COMPLETED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Нельзя добавлять комментарии в завершённую ППН.");
        }

        ProgramTask task = taskRepository.findByIdAndProgramIdForUpdate(programId, taskId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Задача не найдена в указанной ППН."));

        ProgramTaskComment comment = new ProgramTaskComment();
        comment.setTask(task);
        comment.setAuthor(author);
        comment.setContent(request.content().trim());

        ProgramTaskComment savedComment = commentRepository.save(comment);

        // Определяем второго участника пары.
        User recipient = program.getMentorship().getMentor().getId().equals(author.getId())
                ? program.getMentorship().getMentee()
                : program.getMentorship().getMentor();

        notificationService.create(
                recipient,
                author,
                NotificationType.TASK_COMMENT_ADDED,
                "Новый комментарий к задаче",
                buildFullName(author) + " оставил(а) комментарий к задаче: " + task.getTitle(),
                "TASK",
                task.getId()
        );

        return toResponse(savedComment);
    }

    /**
     * Проверяет, что пользователь является участником пары.
     */
    private void requireParticipant(MentorshipProgram program, User user) {
        boolean isMentor = program.getMentorship()
                .getMentor()
                .getId()
                .equals(user.getId());

        boolean isMentee = program.getMentorship()
                .getMentee()
                .getId()
                .equals(user.getId());

        if (!isMentor && !isMentee) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "У вас нет доступа к комментариям этой ППН.");
        }
    }

    private ProgramTaskCommentResponse toResponse(ProgramTaskComment comment) {
        User author = comment.getAuthor();

        return new ProgramTaskCommentResponse(
                comment.getId(),
                comment.getTask().getId(),
                author.getId(),
                buildFullName(author),
                author.getRole().getCode(),
                comment.getContent(),
                comment.getCreatedAt()
        );
    }

    private String buildFullName(User user) {
        return String.join(
                " ",
                user.getLastName(),
                user.getFirstName(),
                user.getMiddleName() == null ? "" : user.getMiddleName()
        ).trim().replaceAll("\\s+", " ");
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
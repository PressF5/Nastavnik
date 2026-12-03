package org.donriro.nastavnik.program.service;

import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.mentorship.entity.AcademicYear;
import org.donriro.nastavnik.mentorship.entity.Mentorship;
import org.donriro.nastavnik.mentorship.repository.MentorshipRepository;
import org.donriro.nastavnik.mentorship.status.MentorshipStatus;
import org.donriro.nastavnik.program.dto.request.CreateMentorshipProgramRequest;
import org.donriro.nastavnik.program.dto.response.MentorshipProgramResponse;
import org.donriro.nastavnik.program.dto.response.ProgramStageResponse;
import org.donriro.nastavnik.program.entity.MentorshipProgram;
import org.donriro.nastavnik.program.entity.ProgramStage;
import org.donriro.nastavnik.program.repository.MentorshipProgramRepository;
import org.donriro.nastavnik.program.status.ProgramStageType;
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

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MentorshipProgramService {

    private final MentorshipRepository mentorshipRepository;
    private final MentorshipProgramRepository programRepository;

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
        LocalDate startDate = request.startDate();
        LocalDate endDate = request.endDate();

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
                        .toList()
        );
    }
}
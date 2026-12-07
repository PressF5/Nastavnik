package org.donriro.nastavnik.program.service;

import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.program.dto.response.ProgramDocumentGenerationResponse;
import org.donriro.nastavnik.program.dto.response.ProgramEventResponse;
import org.donriro.nastavnik.program.entity.*;
import org.donriro.nastavnik.program.mapper.ProgramEventDetailsMapper;
import org.donriro.nastavnik.program.pdf.ProgramDocumentPdfGenerator;
import org.donriro.nastavnik.program.repository.*;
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

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProgramDocumentGenerationService {

    private final MentorshipProgramRepository programRepository;
    private final ProgramDocumentGenerationRepository generationRepository;
    private final ProgramTaskRepository taskRepository;
    private final ProgramStageRepository stageRepository;
    private final ProfessionalDeficitRepository deficitRepository;
    private final ProgramEventRepository programEventRepository;
    private final ProgramTaskEventRepository taskEventRepository;
    private final ProgramTaskMaterialRepository materialRepository;
    private final ProgramEventDetailsMapper eventDetailsMapper;
    private final ProgramDocumentPdfGenerator pdfGenerator;

    /**
     * Возвращает историю генерации PDF конкретной ППН.
     */
    public List<ProgramDocumentGenerationResponse> getHistory(Long programId) {
        User currentUser = getCurrentUser();

        requireActiveAccount(currentUser);
        requireParticipantRole(currentUser);

        MentorshipProgram program = programRepository.findById(programId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "ППН не найдена."));

        requireProgramAccess(program, currentUser);

        return generationRepository
                .findAllByProgram_IdOrderByGeneratedAtDesc(programId)
                .stream()
                .map(generation -> new ProgramDocumentGenerationResponse(
                        generation.getId(),
                        buildFullName(generation.getGeneratedBy()),
                        generation.getGeneratedAt()))
                .toList();
    }

    /**
     * Формирует PDF завершённой ППН и сохраняет запись в истории генераций.
     */
    @Transactional
    public byte[] generatePdf(Long programId) {
        User currentUser = getCurrentUser();

        requireActiveAccount(currentUser);
        requireParticipantRole(currentUser);

        MentorshipProgram program = programRepository.findById(programId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "ППН не найдена."));

        requireProgramAccess(program, currentUser);

        if (program.getStatus() != ProgramStatus.COMPLETED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Сформировать PDF можно только после завершения ППН.");
        }

        List<ProgramStage> stages = stageRepository.findAllByProgram_IdOrderBySortOrderAsc(programId);
        List<ProgramTask> tasks = taskRepository.findAllByProgram_IdOrderByStage_SortOrderAscDueDateAsc(programId);
        List<ProfessionalDeficit> deficits = deficitRepository.findAllByProgram_IdOrderByCreatedAtAsc(programId);
        List<ProgramEvent> events = programEventRepository.findAllByProgram_IdOrderByEvent_StartAtAsc(programId);
        List<Long> taskIds = tasks.stream().map(ProgramTask::getId).toList();
        List<ProgramTaskMaterial> materials = taskIds.isEmpty() ? List.of() : materialRepository.findAllByTask_IdInOrderByTask_IdAscSortOrderAscIdAsc(taskIds);
        List<ProgramTaskEvent> taskEvents = taskIds.isEmpty() ? List.of() : taskEventRepository.findAllByTask_IdIn(taskIds);
        Map<Long, List<ProgramTaskMaterial>> materialsByTask =
                materials.stream().collect(Collectors.groupingBy(material -> material.getTask().getId()));
        Map<Long, List<ProgramTaskEvent>> taskEventsByTask =
                taskEvents.stream().collect(Collectors.groupingBy(taskEvent -> taskEvent.getTask().getId()));
        Map<Long, ProgramEventResponse.EventDetailsResponse> eventDetails =
                eventDetailsMapper.toMap(
                        events.stream()
                                .map(ProgramEvent::getEvent)
                                .toList());
        byte[] pdf = pdfGenerator.generate(
                program,
                stages,
                tasks,
                deficits,
                events,
                materialsByTask,
                taskEventsByTask,
                eventDetails
        );

        ProgramDocumentGeneration generation = new ProgramDocumentGeneration();
        generation.setProgram(program);
        generation.setGeneratedBy(currentUser);
        generation.setGeneratedAt(Instant.now());

        generationRepository.save(generation);

        return pdf;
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

    private void requireParticipantRole(User user) {
        if (user.getRole() == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Недостаточно прав для просмотра документов ППН.");
        }

        RoleCode roleCode = user.getRole().getCode();

        if (roleCode != RoleCode.MENTOR && roleCode != RoleCode.MENTEE) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Просматривать документы ППН могут только участники наставнической пары.");
        }
    }

    private void requireProgramAccess(MentorshipProgram program, User currentUser) {
        boolean isMentor = program.getMentorship()
                .getMentor()
                .getId()
                .equals(currentUser.getId());

        boolean isMentee = program.getMentorship()
                .getMentee()
                .getId()
                .equals(currentUser.getId());

        if (!isMentor && !isMentee) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "У вас нет доступа к документам этой ППН.");
        }
    }

    private String buildFullName(User user) {
        return String.join(" ",
                        user.getLastName(),
                        user.getFirstName(),
                        user.getMiddleName() == null ? "" : user.getMiddleName())
                .trim()
                .replaceAll("\\s+", " ");
    }
}
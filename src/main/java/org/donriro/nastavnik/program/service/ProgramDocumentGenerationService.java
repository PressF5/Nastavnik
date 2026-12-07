package org.donriro.nastavnik.program.service;

import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.program.dto.response.ProgramDocumentGenerationResponse;
import org.donriro.nastavnik.program.entity.MentorshipProgram;
import org.donriro.nastavnik.program.repository.MentorshipProgramRepository;
import org.donriro.nastavnik.program.repository.ProgramDocumentGenerationRepository;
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
public class ProgramDocumentGenerationService {

    private final MentorshipProgramRepository programRepository;
    private final ProgramDocumentGenerationRepository generationRepository;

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
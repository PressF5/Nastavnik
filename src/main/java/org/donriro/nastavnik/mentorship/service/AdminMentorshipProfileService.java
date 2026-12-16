package org.donriro.nastavnik.mentorship.service;

import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.mentorship.dto.AdminMentorshipProfileResponse;
import org.donriro.nastavnik.mentorship.entity.Mentorship;
import org.donriro.nastavnik.mentorship.repository.MentorshipRepository;
import org.donriro.nastavnik.security.principal.CustomUserDetails;
import org.donriro.nastavnik.user.entity.User;
import org.donriro.nastavnik.user.repository.UserRepository;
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
public class AdminMentorshipProfileService {

    private final UserRepository userRepository;
    private final MentorshipRepository mentorshipRepository;

    /**
     * Возвращает связи наставничества пользователя
     * в пределах организационной области администратора.
     */
    public List<AdminMentorshipProfileResponse> getUserMentorships(Long targetUserId) {
        User actor = getCurrentUser();

        requireActiveAdmin(actor);

        User target = userRepository.findByIdWithOrganizationContext(targetUserId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Пользователь не найден."
                ));

        if (!hasProfileViewScope(actor, target)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "У вас нет доступа к связям наставничества этого пользователя."
            );
        }

        if (target.getRole() == null
                || (target.getRole().getCode() != RoleCode.MENTOR
                && target.getRole().getCode() != RoleCode.MENTEE)) {
            return List.of();
        }

        List<Mentorship> mentorships = switch (actor.getRole().getCode()) {
            case REGION_ADMIN ->
                    mentorshipRepository.findAllForRegionAdminProfile(
                            target.getId(),
                            actor.getRegion().getId()
                    );
            case MSU_ADMIN ->
                    mentorshipRepository.findAllForMsuAdminProfile(
                            target.getId(),
                            actor.getMsu().getId()
                    );
            case OO_ADMIN ->
                    mentorshipRepository.findAllForOrganizationAdminProfile(
                            target.getId(),
                            actor.getEducationalOrganization().getId()
                    );
            default -> throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Недостаточно прав для просмотра связей наставничества."
            );
        };

        boolean targetIsMentor = target.getRole().getCode() == RoleCode.MENTOR;

        return mentorships.stream()
                .map(mentorship -> toResponse(mentorship, targetIsMentor))
                .toList();
    }

    private AdminMentorshipProfileResponse toResponse(Mentorship mentorship, boolean targetIsMentor) {
        User relatedUser = targetIsMentor ? mentorship.getMentee() : mentorship.getMentor();

        return new AdminMentorshipProfileResponse(
                mentorship.getId(),
                mentorship.getAcademicYear().getId(),
                mentorship.getAcademicYear().getName(),
                mentorship.getStatus(),
                mentorship.getCreatedAt(),
                mentorship.getStartedAt(),
                mentorship.getEndedAt(),
                relatedUser.getId(),
                relatedUser.getFirstName(),
                relatedUser.getLastName(),
                relatedUser.getMiddleName(),
                relatedUser.getRole().getCode(),
                relatedUser.getEducationalOrganization() != null
                        ? relatedUser.getEducationalOrganization().getName()
                        : null
        );
    }

    /**
     * Проверяет, имеет ли администратор право просматривать профиль.
     */
    private boolean hasProfileViewScope(User actor, User target) {
        if (actor.getId().equals(target.getId()) || actor.getRole() == null || target.getRole() == null) {
            return false;
        }

        Long targetMsuId = target.getEducationalOrganization() != null
                && target.getEducationalOrganization().getMsu() != null
                ? target.getEducationalOrganization().getMsu().getId()
                : target.getMsu() != null
                ? target.getMsu().getId()
                : null;

        return switch (actor.getRole().getCode()) {
            case REGION_ADMIN -> actor.getRegion() != null && target.getRegion() != null && actor.getRegion().getId().equals(target.getRegion().getId());
            case MSU_ADMIN -> actor.getMsu() != null && actor.getMsu().getId().equals(targetMsuId);
            case OO_ADMIN -> {
                if (actor.getEducationalOrganization() == null) {
                    yield false;
                }

                Long organizationId = actor.getEducationalOrganization().getId();

                boolean sameOrganization = target.getEducationalOrganization() != null
                        && organizationId.equals(
                        target.getEducationalOrganization().getId());

                boolean mentorOfOwnMentee = target.getRole().getCode() == RoleCode.MENTOR
                        && mentorshipRepository
                        .existsByMentor_IdAndMentee_EducationalOrganization_Id(target.getId(), organizationId);

                yield sameOrganization || mentorOfOwnMentee;
            }

            default -> false;
        };
    }

    private void requireActiveAdmin(User actor) {
        if (actor.getRole() == null || !List.of(RoleCode.REGION_ADMIN, RoleCode.MSU_ADMIN, RoleCode.OO_ADMIN).contains(actor.getRole().getCode())
                || actor.getAccountStatus() != AccountStatus.ACCEPTED || actor.isBlocked()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "У вас нет прав для просмотра связей наставничества.");
        }
    }

    private User getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null || !(authentication.getPrincipal() instanceof CustomUserDetails userDetails)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Необходимо авторизоваться.");
        }

        return userDetails.getUser();
    }
}

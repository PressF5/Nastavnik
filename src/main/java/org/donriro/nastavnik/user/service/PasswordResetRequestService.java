package org.donriro.nastavnik.user.service;

import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.notification.repository.NotificationRepository;
import org.donriro.nastavnik.notification.service.NotificationService;
import org.donriro.nastavnik.security.service.RefreshTokenService;
import org.donriro.nastavnik.notification.status.NotificationType;
import org.donriro.nastavnik.user.dto.request.PasswordResetRequest;
import org.donriro.nastavnik.user.entity.User;
import org.donriro.nastavnik.user.repository.UserRepository;
import org.donriro.nastavnik.user.role.RoleCode;
import org.donriro.nastavnik.user.status.AccountStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class PasswordResetRequestService {

    private final UserRepository userRepository;
    private final NotificationRepository notificationRepository;
    private final NotificationService notificationService;
    private final RefreshTokenService refreshTokenService;

    @Transactional
    public void submit(PasswordResetRequest request) {
        if (request.role() == null) {
            return;
        }

        User target = userRepository.findByEmailWithSecurityData(request.email().trim())
                .filter(user -> user.getAccountStatus() == AccountStatus.ACCEPTED && !user.isBlocked())
                .filter(user -> user.getRole().getCode() == request.role())
                .filter(user -> same(user.getFirstName(), request.firstName())
                        && same(user.getLastName(), request.lastName())
                        && sameNullable(user.getMiddleName(), request.middleName()))
                .orElse(null);

        if (target == null || notificationRepository.existsByActor_IdAndTypeAndRelatedEntityType(
                target.getId(), NotificationType.PASSWORD_RESET_REQUEST, "PASSWORD_RESET_REQUEST")) {
            return;
        }

        List<User> recipients = findRecipients(target);
        if (recipients.isEmpty()) {
            return;
        }

        // Отзываем refresh-токены, чтобы пользователь не мог продлить существующие сессии.
        refreshTokenService.revokeAllForUser(target.getId());

        for (User recipient : recipients) {
            notificationService.create(
                    recipient,
                    target,
                    NotificationType.PASSWORD_RESET_REQUEST,
                    "Заявка на сброс пароля",
                    "Пользователь " + fullName(target) + " запросил сброс пароля.",
                    "PASSWORD_RESET_REQUEST",
                    target.getId()
            );
        }
    }

    private List<User> findRecipients(User target) {
        RoleCode role = target.getRole().getCode();
        return switch (role) {
            case MENTEE -> target.getEducationalOrganization() == null ? List.of()
                    : userRepository.findAllByRole_CodeAndEducationalOrganization_IdAndAccountStatusAndBlockedFalse(
                            RoleCode.OO_ADMIN, target.getEducationalOrganization().getId(), AccountStatus.ACCEPTED);
            case MENTOR, OO_ADMIN -> {
                Long msuId = target.getMsu() != null ? target.getMsu().getId()
                        : target.getEducationalOrganization() != null && target.getEducationalOrganization().getMsu() != null
                        ? target.getEducationalOrganization().getMsu().getId() : null;
                yield msuId == null ? List.of()
                        : userRepository.findAllByRole_CodeAndMsu_IdAndAccountStatusAndBlockedFalse(
                                RoleCode.MSU_ADMIN, msuId, AccountStatus.ACCEPTED);
            }
            case MSU_ADMIN -> target.getRegion() == null ? List.of()
                    : userRepository.findAllByRole_CodeAndRegion_IdAndAccountStatusAndBlockedFalse(
                            RoleCode.REGION_ADMIN, target.getRegion().getId(), AccountStatus.ACCEPTED);
            case REGION_ADMIN -> target.getRegion() == null ? List.of()
                    : userRepository.findAllByRole_CodeAndRegion_IdAndAccountStatusAndBlockedFalse(
                            RoleCode.REGION_ADMIN, target.getRegion().getId(), AccountStatus.ACCEPTED)
                    .stream()
                    .filter(admin -> !admin.getId().equals(target.getId()))
                    .toList();
            default -> List.of();
        };
    }

    private boolean same(String left, String right) {
        return left != null && right != null && left.trim().equalsIgnoreCase(right.trim());
    }

    private boolean sameNullable(String left, String right) {
        return (left == null || left.isBlank()) ? right == null || right.isBlank() : same(left, right);
    }

    private String fullName(User user) {
        return (user.getLastName() + " " + user.getFirstName()
                + (user.getMiddleName() == null ? "" : " " + user.getMiddleName())).trim();
    }
}
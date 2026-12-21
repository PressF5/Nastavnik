package org.donriro.nastavnik.user.service;

import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.mentorship.service.MentorParticipationService;
import org.donriro.nastavnik.notification.repository.NotificationRepository;
import org.donriro.nastavnik.notification.status.NotificationType;
import org.donriro.nastavnik.profile.value.dto.ProfileValueResponse;
import org.donriro.nastavnik.profile.value.service.ProfileValueService;
import org.donriro.nastavnik.security.service.RefreshTokenService;
import org.donriro.nastavnik.user.dto.response.AdminUserAuditLogResponse;
import org.donriro.nastavnik.user.dto.response.UserProfileResponse;
import org.donriro.nastavnik.user.entity.User;
import org.donriro.nastavnik.user.entity.UserAuditLog;
import org.donriro.nastavnik.user.repository.UserAuditLogRepository;
import org.donriro.nastavnik.user.repository.UserRepository;
import org.donriro.nastavnik.user.role.RoleCode;
import org.donriro.nastavnik.user.status.AccountStatus;
import org.donriro.nastavnik.user.status.AuditSource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;

import static org.donriro.nastavnik.user.role.RoleCode.MSU_ADMIN;
import static org.donriro.nastavnik.user.role.RoleCode.OO_ADMIN;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserApprovalService {

    private static final String TEMPORARY_PASSWORD = "Password123!";

    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokenService;

    private final UserRepository userRepository;
    private final UserAuditLogRepository userAuditLogRepository;
    private final ProfileValueService profileValueService;
    private final MentorParticipationService mentorParticipationService;
    private final NotificationRepository notificationRepository;

    public List<User> getPendingUsers(Long actorId) {
        User actor = getUser(actorId);
        return userRepository.findAllByAccountStatus(AccountStatus.PENDING).stream()
                .filter(target -> canManage(actor, target))
                .toList();
    }

    @Transactional
    public User approve(Long actorId, Long targetId) {
        return changeStatus(actorId, targetId, AccountStatus.ACCEPTED);
    }

    @Transactional
    public User reject(Long actorId, Long targetId) {
        return changeStatus(actorId, targetId, AccountStatus.REJECTED);
    }

    @Transactional
    public User restoreApproval(Long actorId, Long targetId) {
        User actor = getUser(actorId);
        User target = getUser(targetId);

        if (actor.getId().equals(target.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Нельзя восстановить собственную заявку.");
        }

        if (actor.getAccountStatus() != AccountStatus.ACCEPTED
                || actor.isBlocked()
                || target.getAccountStatus() != AccountStatus.REJECTED
                || !hasManagementScope(actor, target)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "У вас нет прав на восстановление этой заявки.");
        }

        AccountStatus oldStatus = target.getAccountStatus();
        target.setAccountStatus(AccountStatus.ACCEPTED);

        User savedUser = userRepository.save(target);
        mentorParticipationService.ensureParticipationForNotCompletedYears(savedUser);

        UserAuditLog auditLog = new UserAuditLog();
        auditLog.setUser(target);
        auditLog.setActor(actor);
        auditLog.setAction("APPROVAL_RESTORED");
        auditLog.setOldAccountStatus(oldStatus);
        auditLog.setNewAccountStatus(AccountStatus.ACCEPTED);
        auditLog.setOldIsBlocked(target.isBlocked());
        auditLog.setNewIsBlocked(target.isBlocked());
        auditLog.setSource(AuditSource.USER);

        userAuditLogRepository.save(auditLog);

        return savedUser;
    }

    @Transactional
    public User blockUser(Long actorId, Long targetId) {
        return changeBlockedStatus(actorId, targetId, true);
    }

    @Transactional
    public User unblockUser(Long actorId, Long targetId) {
        return changeBlockedStatus(actorId, targetId, false);
    }

    public Page<User> getUsers(
            Long actorId,
            RoleCode role,
            AccountStatus status,
            Boolean blocked,
            String search,
            boolean passwordResetRequestsOnly,
            Pageable pageable
    ) {
        User actor = userRepository.findByIdWithOrganizationContext(actorId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Администратор не найден."
                ));

        if (actor.getAccountStatus() != AccountStatus.ACCEPTED || actor.isBlocked()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "У вас нет прав на просмотр списка пользователей."
            );
        }

        RoleCode actorRole = actor.getRole().getCode();
        // Проверяем наличие организационной области администратора.
        switch (actorRole) {
            case REGION_ADMIN -> {
                predicates.add(cb.equal(
                        root.get("region").get("id"),
                        actor.getRegion().getId()
                ));

                if (passwordResetRequestsOnly) {
                    predicates.add(root.get("role").get("code").in(
                            RoleCode.REGION_ADMIN,
                            MSU_ADMIN,
                            OO_ADMIN
                    ));
                } else {
                    // Любой администратор региона видит ожидающие подтверждения
                    // заявки других региональных администраторов своего региона.
                    // Подтверждённые региональные администраторы не попадают
                    // в обычный список пользователей.
                    predicates.add(cb.or(
                            cb.and(
                                    cb.equal(root.get("role").get("code"), RoleCode.REGION_ADMIN),
                                    cb.equal(root.get("accountStatus"), AccountStatus.PENDING)
                            ),
                            root.get("role").get("code").in(
                                    MSU_ADMIN,
                                    OO_ADMIN
                            )
                    ));
                }
            }
            case MSU_ADMIN -> {
                if (actor.getMsu() == null) {
                    throw new ResponseStatusException(
                            HttpStatus.FORBIDDEN,
                            "Для администратора не определено МСУ."
                    );
                }
            }
            case OO_ADMIN -> {
                if (actor.getEducationalOrganization() == null) {
                    throw new ResponseStatusException(
                            HttpStatus.FORBIDDEN,
                            "Для администратора не определена образовательная организация."
                    );
                }
            }
            default -> throw new AccessDeniedException(
                    "Недостаточно прав для просмотра списка пользователей."
            );
        }

        Specification<User> specification = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            // Поиск по электронной почте и ФИО.
            if (search != null && !search.isBlank()) {
                String normalizedSearch = search.trim()
                        .replaceAll("\\s+", " ")
                        .toLowerCase();

                String pattern = "%" + escapeLikePattern(normalizedSearch) + "%";

                var emailExpression = cb.lower(root.get("email"));

                var lastNameFirstName = cb.lower(
                        cb.concat(
                                cb.concat(root.get("lastName"), " "),
                                cb.concat(
                                        cb.concat(root.get("firstName"), " "),
                                        cb.coalesce(root.get("middleName"), "")
                                )
                        )
                );

                var firstNameLastName = cb.lower(
                        cb.concat(
                                cb.concat(root.get("firstName"), " "),
                                cb.concat(
                                        cb.concat(root.get("lastName"), " "),
                                        cb.coalesce(root.get("middleName"), "")
                                )
                        )
                );

                predicates.add(cb.or(
                        cb.like(emailExpression, pattern, '\\'),
                        cb.like(lastNameFirstName, pattern, '\\'),
                        cb.like(firstNameLastName, pattern, '\\')
                ));
            }

            if (passwordResetRequestsOnly) {
                List<Long> requestUserIds = notificationRepository
                        .findAllByRecipient_IdAndTypeAndRelatedEntityType(actorId, NotificationType.PASSWORD_RESET_REQUEST, "PASSWORD_RESET_REQUEST")
                        .stream()
                        .filter(notification -> notification.getActor() != null)
                        .map(notification -> notification.getActor().getId())
                        .distinct()
                        .toList();
                predicates.add(requestUserIds.isEmpty()
                        ? cb.disjunction()
                        : root.get("id").in(requestUserIds));
            }

            // Фильтр по роли.
            if (role != null) {
                predicates.add(cb.equal(root.get("role").get("code"), role));
            }

            // Фильтр по статусу аккаунта.
            if (status != null) {
                predicates.add(cb.equal(root.get("accountStatus"), status));
            }

            // Фильтр по блокировке.
            if (blocked != null) {
                predicates.add(cb.equal(root.get("blocked"), blocked));
            }

            // Ограничиваем список ролями и организационной областью администратора.
            switch (actorRole) {
                case REGION_ADMIN -> {
                    predicates.add(cb.equal(
                            root.get("region").get("id"),
                            actor.getRegion().getId()
                    ));

                    if (passwordResetRequestsOnly) {
                        predicates.add(root.get("role").get("code").in(
                                RoleCode.REGION_ADMIN,
                                MSU_ADMIN,
                                OO_ADMIN
                        ));
                    } else {
                        // Любой администратор региона видит ожидающие подтверждения
                        // заявки других региональных администраторов своего региона.
                        // Подтверждённые региональные администраторы не попадают
                        // в обычный список пользователей.
                        predicates.add(cb.or(
                                cb.and(
                                        cb.equal(root.get("role").get("code"), RoleCode.REGION_ADMIN),
                                        cb.equal(root.get("accountStatus"), AccountStatus.PENDING)
                                ),
                                root.get("role").get("code").in(
                                        MSU_ADMIN,
                                        OO_ADMIN
                                )
                        ));
                    }
                        predicates.add(root.get("role").get("code").in(
                                MSU_ADMIN,
                                OO_ADMIN
                        ));
                    }
                }

                case MSU_ADMIN -> {
                    Long actorMsuId = actor.getMsu().getId();

                    // Оба соединения должны быть LEFT JOIN:
                    // пользователь может быть связан с МСУ напрямую или через ОО.
                    var userMsu = root.join("msu", JoinType.LEFT);

                    var educationalOrganization = root.join(
                            "educationalOrganization",
                            JoinType.LEFT
                    );

                    var organizationMsu = educationalOrganization.join(
                            "msu",
                            JoinType.LEFT
                    );

                    predicates.add(cb.or(
                            cb.equal(userMsu.get("id"), actorMsuId),
                            cb.equal(organizationMsu.get("id"), actorMsuId)
                    ));

                    predicates.add(root.get("role").get("code").in(
                            OO_ADMIN,
                            RoleCode.MENTOR
                    ));
                }

                case OO_ADMIN -> {
                    predicates.add(cb.equal(
                            root.get("educationalOrganization").get("id"),
                            actor.getEducationalOrganization().getId()
                    ));

                    predicates.add(root.get("role").get("code").in(RoleCode.MENTEE));
                }

                default -> throw new AccessDeniedException("Недостаточно прав для просмотра списка пользователей.");
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return userRepository.findAll(specification, pageable);
    }

    @Transactional
    public void resetPassword(Long actorId, Long targetId) {
        User actor = userRepository.findByIdWithOrganizationContext(actorId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Администратор не найден."
                ));

        User target = userRepository.findByIdWithOrganizationContext(targetId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Пользователь не найден."
                ));

        if (actor.getAccountStatus() != AccountStatus.ACCEPTED || actor.isBlocked()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "У вас нет прав на сброс пароля."
            );
        }

        if (!hasPasswordResetScope(actor, target)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "У вас нет прав на сброс пароля этого пользователя."
            );
        }

        if (target.getAccountStatus() != AccountStatus.ACCEPTED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Сбрасывать пароль можно только подтверждённым пользователям."
            );
        }

        AccountStatus oldAccountStatus = target.getAccountStatus();
        boolean oldBlockedStatus = target.isBlocked();

        target.setPasswordHash(passwordEncoder.encode(TEMPORARY_PASSWORD));
        target.setMustChangePassword(true);

        userRepository.save(target);

        // Отзываем все ранее выданные refresh-токены.
        refreshTokenService.revokeAllForUser(target.getId());

        // Сохраняем факт административного сброса пароля.
        UserAuditLog auditLog = new UserAuditLog();
        auditLog.setUser(target);
        auditLog.setActor(actor);
        auditLog.setAction("PASSWORD_RESET");
        auditLog.setOldAccountStatus(oldAccountStatus);
        auditLog.setNewAccountStatus(oldAccountStatus);
        auditLog.setOldIsBlocked(oldBlockedStatus);
        auditLog.setNewIsBlocked(oldBlockedStatus);
        auditLog.setSource(AuditSource.USER);

        userAuditLogRepository.save(auditLog);
        notificationRepository.deleteByActor_IdAndTypeAndRelatedEntityType(
                target.getId(), NotificationType.PASSWORD_RESET_REQUEST, "PASSWORD_RESET_REQUEST");
    }

    /**
     * Возвращает подробную информацию о пользователе
     * в пределах организационной области администратора.
     */
    public UserProfileResponse getUserProfile(Long actorId, Long targetId) {
        User actor = userRepository.findByIdWithOrganizationContext(actorId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Администратор не найден."));

        User target = userRepository.findByIdWithOrganizationContext(targetId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Пользователь не найден."));

        if (actor.getAccountStatus() != AccountStatus.ACCEPTED || actor.isBlocked()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "У вас нет прав на просмотр профиля.");
        }

        if (!hasProfileViewScope(actor, target)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "У вас нет доступа к профилю этого пользователя.");
        }

        List<ProfileValueResponse> profileValues = profileValueService.getAllForUser(target.getId());

        return UserProfileResponse.from(target, profileValues);
    }

    /**
     * Возвращает историю административных действий с пользователем.
     */
    public List<AdminUserAuditLogResponse> getUserAuditHistory(
            Long actorId,
            Long targetId
    ) {
        User actor = userRepository.findByIdWithOrganizationContext(actorId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Администратор не найден."
                ));

        User target = userRepository.findByIdWithOrganizationContext(targetId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Пользователь не найден."
                ));

        if (actor.getAccountStatus() != AccountStatus.ACCEPTED || actor.isBlocked()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "У вас нет прав на просмотр истории действий."
            );
        }

        if (!hasProfileViewScope(actor, target)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "У вас нет доступа к истории действий этого пользователя."
            );
        }

        return userAuditLogRepository
                .findAllByUser_IdOrderByCreatedAtDescIdDesc(targetId)
                .stream()
                .map(AdminUserAuditLogResponse::from)
                .toList();
    }

    private boolean hasPasswordResetScope(User actor, User target) {
        if (actor.getId().equals(target.getId())) {
            return false;
        }

        if (actor.getRole() == null || target.getRole() == null) {
            return false;
        }

        RoleCode actorRole = actor.getRole().getCode();
        RoleCode targetRole = target.getRole().getCode();

        return switch (actorRole) {
            case REGION_ADMIN ->
                    (targetRole == RoleCode.REGION_ADMIN
                            || targetRole == MSU_ADMIN
                            || targetRole == OO_ADMIN)
                            && sameRegion(actor, target);

            case MSU_ADMIN ->
                    (targetRole == OO_ADMIN
                            || targetRole == RoleCode.MENTOR)
                            && sameMsu(actor, target);

            case OO_ADMIN ->
                    targetRole == RoleCode.MENTEE
                            && sameOrganization(actor, target);

            default -> false;
        };
    }

    /**
     * Проверяет доступ к просмотру профиля.
     * Правила просмотра не зависят от прав подтверждения или блокировки.
     */
    private boolean hasProfileViewScope(User actor, User target) {
        if (actor.getId().equals(target.getId())) {
            return false;
        }

        if (actor.getRole() == null || target.getRole() == null) {
            return false;
        }

        Long targetMsuId = target.getEducationalOrganization() != null
                && target.getEducationalOrganization().getMsu() != null
                ? target.getEducationalOrganization().getMsu().getId()
                : target.getMsu() != null
                ? target.getMsu().getId()
                : null;

        RoleCode targetRole = target.getRole().getCode();

        return switch (actor.getRole().getCode()) {
            case REGION_ADMIN ->
                    (targetRole == MSU_ADMIN || targetRole == OO_ADMIN)
                            && actor.getRegion() != null
                            && target.getRegion() != null
                            && actor.getRegion().getId().equals(target.getRegion().getId());
            case MSU_ADMIN ->
                    (targetRole == OO_ADMIN || targetRole == RoleCode.MENTOR)
                            && actor.getMsu() != null
                            && actor.getMsu().getId().equals(targetMsuId);
            case OO_ADMIN ->
                    targetRole == RoleCode.MENTEE
                            && actor.getEducationalOrganization() != null
                            && target.getEducationalOrganization() != null
                            && actor.getEducationalOrganization().getId().equals(
                            target.getEducationalOrganization().getId());
            default -> false;
        };
    }


    private String escapeLikePattern(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }

    private User changeBlockedStatus(Long actorId, Long targetId, boolean newBlockedStatus) {
        User actor = getUser(actorId);
        User target = getUser(targetId);

        // Нельзя блокировать или разблокировать собственный аккаунт.
        if (actor.getId().equals(target.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Нельзя изменять статус блокировки собственного аккаунта.");
        }

        // Управлять аккаунтами может только действующий незаблокированный администратор.
        if (actor.getAccountStatus() != AccountStatus.ACCEPTED || actor.isBlocked()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "У вас нет прав на выполнение этой операции.");
        }

        // Блокировка и разблокировка применяются только к подтверждённым аккаунтам.
        if (target.getAccountStatus() != AccountStatus.ACCEPTED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Блокировать или разблокировать можно только подтверждённый аккаунт.");
        }

        // Проверяем роль администратора и организационную область его полномочий.
        if (!hasManagementScope(actor, target)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "У вас нет прав на управление этим пользователем.");
        }

        boolean oldBlockedStatus = target.isBlocked();

        // Не считаем повторное действие успешным изменением.
        if (oldBlockedStatus == newBlockedStatus) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, newBlockedStatus ? "Аккаунт уже заблокирован." : "Аккаунт уже разблокирован.");
        }

        target.setBlocked(newBlockedStatus);
        User savedUser = userRepository.save(target);

        // При разблокировке восстанавливаем отсутствующие записи участия наставника.
        if (!newBlockedStatus) {
            mentorParticipationService.ensureParticipationForNotCompletedYears(savedUser);
        }

        // Сохраняем историю изменения блокировки.
        UserAuditLog auditLog = new UserAuditLog();
        auditLog.setUser(savedUser);
        auditLog.setActor(actor);
        auditLog.setAction(newBlockedStatus ? "ACCOUNT_BLOCKED" : "ACCOUNT_UNBLOCKED");
        auditLog.setOldAccountStatus(target.getAccountStatus());
        auditLog.setNewAccountStatus(target.getAccountStatus());
        auditLog.setOldIsBlocked(oldBlockedStatus);
        auditLog.setNewIsBlocked(newBlockedStatus);
        auditLog.setSource(AuditSource.USER);

        userAuditLogRepository.save(auditLog);

        return savedUser;
    }

    private User changeStatus(Long actorId, Long targetId, AccountStatus newStatus) {
        User actor = getUser(actorId);
        User target = userRepository.findByIdForUpdate(targetId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Пользователь не найден: " + targetId
                ));

        if (actor.getId().equals(target.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Нельзя согласовать собственную заявку.");
        }

        if (!canManage(actor, target)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "У вас нет прав на обработку этой заявки.");
        }

        if (target.getAccountStatus() != AccountStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Заявка уже обработана.");
        }

        AccountStatus oldStatus = target.getAccountStatus();
        target.setAccountStatus(newStatus);

        User savedUser = userRepository.save(target);

        // Создаём записи участия, если подтверждённый пользователь является наставником.
        if (newStatus == AccountStatus.ACCEPTED) {
            mentorParticipationService.ensureParticipationForNotCompletedYears(savedUser);
        }

        UserAuditLog auditLog = new UserAuditLog();
        auditLog.setUser(target);
        auditLog.setActor(actor);
        auditLog.setAction(newStatus == AccountStatus.ACCEPTED ? "APPROVED" : "REJECTED");
        auditLog.setOldAccountStatus(oldStatus);
        auditLog.setNewAccountStatus(newStatus);
        auditLog.setOldIsBlocked(target.isBlocked());
        auditLog.setNewIsBlocked(target.isBlocked());
        auditLog.setSource(AuditSource.USER);
        userAuditLogRepository.save(auditLog);

        return savedUser;
    }

    /**
     * Проверяет, может ли администратор обработать заявку:
     * подтвердить или отклонить её.
     * Для этой операции действуют отдельные правила доступа.
     * Они не расширяют полномочия на блокировку аккаунтов
     * и восстановление отклонённых заявок.
     */
    private boolean canManage(User actor, User target) {
        return actor.getAccountStatus() == AccountStatus.ACCEPTED
                && !actor.isBlocked()
                && target.getAccountStatus() == AccountStatus.PENDING
                && hasApprovalScope(actor, target);
    }

    /**
     * Проверяет полномочия администратора именно на подтверждение
     * или отклонение заявки.
     */
    private boolean hasApprovalScope(User actor, User target) {
        RoleCode actorRole = actor.getRole().getCode();
        RoleCode targetRole = target.getRole().getCode();

        return switch (actorRole) {
            // Администратор региона:
            // подтверждает администраторов МСУ и администраторов ОО
            // только в пределах своего региона.
            case REGION_ADMIN -> {
                if (!sameRegion(actor, target)) {
                    yield false;
                }

                if (targetRole == RoleCode.REGION_ADMIN) {
                    // Любой действующий администратор этого же региона
                    // может подтвердить или отклонить заявку другого регионального администратора.
                    yield !actor.getId().equals(target.getId());
                }

                yield targetRole == MSU_ADMIN
                        || targetRole == OO_ADMIN;
            }

            // Администратор МСУ:
            // подтверждает администраторов ОО и наставников
            // только в пределах своего МСУ.
            case MSU_ADMIN -> (targetRole == OO_ADMIN || targetRole == RoleCode.MENTOR) && sameMsu(actor, target);

            // Администратор ОО:
            // подтверждает наставляемых своей организации.
            case OO_ADMIN -> targetRole == RoleCode.MENTEE && sameOrganization(actor, target);
            default -> false;
        };
    }

    private boolean hasManagementScope(User actor, User target) {
        RoleCode actorRole = actor.getRole().getCode();
        RoleCode targetRole = target.getRole().getCode();

        return switch (actorRole) {
            case REGION_ADMIN -> (targetRole == MSU_ADMIN || targetRole == OO_ADMIN) && sameRegion(actor, target);
            case MSU_ADMIN -> (targetRole == OO_ADMIN || targetRole == RoleCode.MENTOR) && sameMsu(actor, target);
            case OO_ADMIN -> targetRole == RoleCode.MENTEE && sameOrganization(actor, target);
            default -> false;
        };
    }

    private boolean sameRegion(User actor, User target) {
        return actor.getRegion() != null && target.getRegion() != null && actor.getRegion().getId().equals(target.getRegion().getId());
    }

    private boolean sameMsu(User actor, User target) {
        if (actor.getMsu() == null) {
            return false;
        }

        Long actorMsuId = actor.getMsu().getId();

        boolean sameDirectMsu = target.getMsu() != null
                && actorMsuId.equals(target.getMsu().getId());

        boolean sameOrganizationMsu = target.getEducationalOrganization() != null
                && target.getEducationalOrganization().getMsu() != null
                && actorMsuId.equals(
                target.getEducationalOrganization().getMsu().getId()
        );

        return sameDirectMsu || sameOrganizationMsu;
    }

    private boolean sameOrganization(User actor, User target) {
        return actor.getEducationalOrganization() != null
                && target.getEducationalOrganization() != null
                && actor.getEducationalOrganization()
                    .getId()
                    .equals(target.getEducationalOrganization().getId());
    }

    private User getUser(Long id) {
        return userRepository.findByIdWithRegistrationDetails(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Пользователь не найден: " + id));
    }
}

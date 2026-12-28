package org.donriro.nastavnik.user.service;

import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.mentorship.service.MentorParticipationService;
import org.donriro.nastavnik.mentorship.entity.AcademicYear;
import org.donriro.nastavnik.mentorship.repository.AcademicYearRepository;
import org.donriro.nastavnik.mentorship.repository.MentorParticipationRepository;
import org.donriro.nastavnik.mentorship.repository.MentorshipRepository;
import org.donriro.nastavnik.mentorship.status.MentorshipStatus;
import org.donriro.nastavnik.organization.educationalorganization.entity.EducationalOrganization;
import org.donriro.nastavnik.organization.educationalorganization.repository.EducationalOrganizationRepository;
import org.donriro.nastavnik.organization.msu.entity.Msu;
import org.donriro.nastavnik.organization.msu.repository.MsuRepository;
import org.donriro.nastavnik.user.dto.request.ChangeUserRoleRequest;
import org.donriro.nastavnik.user.entity.Role;
import org.donriro.nastavnik.user.repository.RoleRepository;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.donriro.nastavnik.user.role.RoleCode.MSU_ADMIN;
import static org.donriro.nastavnik.user.role.RoleCode.OO_ADMIN;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserApprovalService {

    private static final String TEMPORARY_PASSWORD = "Password123!";
    private static final String PASSWORD_RESET_REQUEST_ENTITY = "PASSWORD_RESET_REQUEST";

    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokenService;
    private final UserRepository userRepository;
    private final UserAuditLogRepository userAuditLogRepository;
    private final ProfileValueService profileValueService;
    private final MentorParticipationService mentorParticipationService;
    private final NotificationRepository notificationRepository;
    private final RoleRepository roleRepository;
    private final MsuRepository msuRepository;
    private final EducationalOrganizationRepository educationalOrganizationRepository;
    private final MentorshipRepository mentorshipRepository;
    private final AcademicYearRepository academicYearRepository;
    private final MentorParticipationRepository mentorParticipationRepository;
    private final Clock clock;

    // -------------------------------------------------------------------------
    // Заявки на регистрацию
    // -------------------------------------------------------------------------

    public List<User> getPendingUsers(Long actorId) {
        User actor = getUser(actorId);

        return userRepository.findAllByAccountStatus(AccountStatus.PENDING).stream()
                .filter(target -> canApprove(actor, target))
                .toList();
    }

    @Transactional
    public User approve(Long actorId, Long targetId) {
        return changeRegistrationStatus(actorId, targetId, AccountStatus.ACCEPTED);
    }

    @Transactional
    public User reject(Long actorId, Long targetId) {
        return changeRegistrationStatus(actorId, targetId, AccountStatus.REJECTED);
    }

    @Transactional
    public User restoreApproval(Long actorId, Long targetId) {
        User actor = getUser(actorId);
        User target = getUser(targetId);

        if (isSameUser(actor, target)) {
            throw forbidden("Нельзя восстановить собственную заявку.");
        }

        if (!isActiveAdministrator(actor)
                || target.getAccountStatus() != AccountStatus.REJECTED
                || !hasManagementScope(actor, target)) {
            throw forbidden("У вас нет прав на восстановление этой заявки.");
        }

        AccountStatus oldStatus = target.getAccountStatus();
        target.setAccountStatus(AccountStatus.ACCEPTED);

        User saved = userRepository.save(target);
        mentorParticipationService.ensureParticipationForNotCompletedYears(saved);

        saveAudit(
                saved,
                actor,
                "APPROVAL_RESTORED",
                oldStatus,
                AccountStatus.ACCEPTED,
                saved.isBlocked(),
                saved.isBlocked()
        );

        return getUser(saved.getId());
    }

    private User changeRegistrationStatus(Long actorId, Long targetId, AccountStatus newStatus) {
        User actor = getUser(actorId);
        User target = userRepository.findByIdForUpdate(targetId)
                .orElseThrow(() -> notFound("Пользователь не найден: " + targetId));

        if (isSameUser(actor, target)) {
            throw forbidden("Нельзя согласовать собственную заявку.");
        }

        if (!canApprove(actor, target)) {
            throw forbidden("У вас нет прав на обработку этой заявки.");
        }

        if (target.getAccountStatus() != AccountStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Заявка уже обработана.");
        }

        AccountStatus oldStatus = target.getAccountStatus();
        target.setAccountStatus(newStatus);
        User saved = userRepository.save(target);

        if (newStatus == AccountStatus.ACCEPTED) {
            mentorParticipationService.ensureParticipationForNotCompletedYears(saved);
        }

        saveAudit(
                saved,
                actor,
                newStatus == AccountStatus.ACCEPTED ? "APPROVED" : "REJECTED",
                oldStatus,
                newStatus,
                saved.isBlocked(),
                saved.isBlocked()
        );

        return getUser(saved.getId());
    }

    private boolean canApprove(User actor, User target) {
        return isActiveAdministrator(actor)
                && target != null
                && target.getAccountStatus() == AccountStatus.PENDING
                && !isSameUser(actor, target)
                && hasApprovalScope(actor, target);
    }

    /**
     * Правила подтверждения заявок:
     * REGION_ADMIN -> REGION_ADMIN, MSU_ADMIN, OO_ADMIN своего региона;
     * MSU_ADMIN -> OO_ADMIN и MENTOR своего МСУ;
     * OO_ADMIN -> MENTEE своей организации.
     *
     * Любой действующий администратор региона может обработать заявку
     * другого регионального администратора того же региона.
     */
    private boolean hasApprovalScope(User actor, User target) {
        RoleCode actorRole = roleOf(actor);
        RoleCode targetRole = roleOf(target);

        if (actorRole == null || targetRole == null) {
            return false;
        }

        return switch (actorRole) {
            case REGION_ADMIN -> sameRegion(actor, target)
                    && (targetRole == RoleCode.REGION_ADMIN
                    || targetRole == MSU_ADMIN
                    || targetRole == OO_ADMIN
                    || targetRole == RoleCode.MENTOR
                    || targetRole == RoleCode.MENTEE);
            case MSU_ADMIN -> sameMsu(actor, target)
                    && (targetRole == OO_ADMIN || targetRole == RoleCode.MENTOR);
            case OO_ADMIN -> sameOrganization(actor, target)
                    && targetRole == RoleCode.MENTEE;
            default -> false;
        };
    }

    // -------------------------------------------------------------------------
    // Список пользователей
    // -------------------------------------------------------------------------

    /**
     * Возвращает пользователей только в пределах организационной области
     * администратора. Ограничения доступа входят в Specification и поэтому
     * одинаково применяются к содержимому страницы и к общему количеству.
     */
    public Page<User> getUsers(
            Long actorId,
            RoleCode role,
            AccountStatus status,
            Boolean blocked,
            String search,
            Long msuId,
            Long educationalOrganizationId,
            boolean passwordResetRequestsOnly,
            Pageable pageable
    ) {
        User actor = getUser(actorId);
        requireActiveAdministrator(actor);

        RoleCode actorRole = roleOf(actor);
        validateUserListScope(actor, actorRole);
        validateTerritorialFilters(actor, actorRole, msuId, educationalOrganizationId);

        List<Long> passwordResetUserIds = passwordResetRequestsOnly
                ? findPasswordResetRequestUserIds(actorId)
                : List.of();

        Specification<User> specification = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            // Администратор не должен видеть собственную учётную запись в списке пользователей.
            predicates.add(cb.notEqual(root.get("id"), actor.getId()));

            addSearchPredicate(root, cb, predicates, search);
            addOptionalFilters(root, cb, predicates, role, status, blocked);
            addAdministratorScope(root, cb, predicates, actor, actorRole, passwordResetRequestsOnly);
            addTerritorialFilters(root, cb, predicates, msuId, educationalOrganizationId);

            if (passwordResetRequestsOnly) {
                predicates.add(passwordResetUserIds.isEmpty()
                        ? cb.disjunction()
                        : root.get("id").in(passwordResetUserIds));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return userRepository.findAll(specification, pageable);
    }

    /**
     * Формирует группы потенциальных дубликатов в пределах области доступа администратора.
     * Фильтры проверяются на участниках группы, но возвращается группа целиком:
     * поиск по email или выбор роли/организации не разрывает совпадение.
     */
    public Page<List<User>> getDuplicateGroups(
            Long actorId,
            RoleCode role,
            String search,
            Long msuId,
            Long educationalOrganizationId,
            Pageable pageable
    ) {
        User actor = getUser(actorId);
        requireActiveAdministrator(actor);
        RoleCode actorRole = roleOf(actor);
        validateUserListScope(actor, actorRole);
        validateTerritorialFilters(actor, actorRole, msuId, educationalOrganizationId);

        List<User> candidates = new ArrayList<>();
        int candidatePage = 0;
        Page<User> usersPage;
        do {
            usersPage = getUsers(
                    actorId, null, null, null, null, null, null, false,
                    PageRequest.of(candidatePage++, 100, Sort.by(Sort.Direction.ASC, "id"))
            );
            candidates.addAll(usersPage.getContent());
        } while (!usersPage.isLast());

        Map<String, List<User>> grouped = new LinkedHashMap<>();
        for (User candidate : candidates) {
            String key = normalizeDuplicateName(candidate);
            if (!key.isBlank()) {
                grouped.computeIfAbsent(key, ignored -> new ArrayList<>()).add(candidate);
            }
        }

        String normalizedSearch = search == null
                ? ""
                : search.trim().toLowerCase(Locale.forLanguageTag("ru-RU"));
        List<List<User>> matchingGroups = grouped.values().stream()
                .filter(group -> group.size() > 1)
                .filter(group -> group.stream().anyMatch(candidate ->
                        (role == null || roleOf(candidate) == role)
                                && matchesDuplicateMsu(candidate, msuId)
                                && matchesDuplicateOrganization(candidate, educationalOrganizationId)
                                && matchesDuplicateSearch(candidate, normalizedSearch)))
                .toList();

        int start = (int) Math.min(pageable.getOffset(), matchingGroups.size());
        int end = Math.min(start + pageable.getPageSize(), matchingGroups.size());
        return new PageImpl<>(matchingGroups.subList(start, end), pageable, matchingGroups.size());
    }

    private String normalizeDuplicateName(User user) {
        return java.text.Normalizer.normalize(
                        String.join(" ", List.of(
                                user.getLastName() == null ? "" : user.getLastName(),
                                user.getFirstName() == null ? "" : user.getFirstName(),
                                user.getMiddleName() == null ? "" : user.getMiddleName()
                        )).trim(),
                        java.text.Normalizer.Form.NFKC
                )
                .replace('ё', 'е')
                .replace('Ё', 'Е')
                .replaceAll("\\s+", " ")
                .trim()
                .toLowerCase(Locale.forLanguageTag("ru-RU"));
    }

    private boolean matchesDuplicateMsu(User user, Long msuId) {
        if (msuId == null) return true;
        return (user.getMsu() != null && msuId.equals(user.getMsu().getId()))
                || (user.getEducationalOrganization() != null
                && user.getEducationalOrganization().getMsu() != null
                && msuId.equals(user.getEducationalOrganization().getMsu().getId()));
    }

    private boolean matchesDuplicateOrganization(User user, Long organizationId) {
        return organizationId == null
                || (user.getEducationalOrganization() != null
                && organizationId.equals(user.getEducationalOrganization().getId()));
    }

    private boolean matchesDuplicateSearch(User user, String search) {
        if (search.isBlank()) return true;
        String fullName = normalizeDuplicateName(user);
        String email = user.getEmail() == null ? "" : user.getEmail().toLowerCase(Locale.forLanguageTag("ru-RU"));
        return fullName.contains(search) || email.contains(search);
    }

    private void validateTerritorialFilters(
            User actor,
            RoleCode actorRole,
            Long msuId,
            Long educationalOrganizationId
    ) {
        if (msuId == null && educationalOrganizationId == null) {
            return;
        }

        if (actorRole != RoleCode.REGION_ADMIN) {
            throw forbidden("Фильтры МСУ и ОО доступны только региональному администратору.");
        }

        Long regionId = actor.getRegion().getId();

        if (msuId != null && !msuRepository.existsByIdAndRegionId(msuId, regionId)) {
            throw notFound("Выбранное МСУ не найдено в вашем регионе.");
        }

        if (educationalOrganizationId != null
                && !educationalOrganizationRepository.existsByIdAndMsuRegionId(educationalOrganizationId, regionId)) {
            throw notFound("Выбранная образовательная организация не найдена в вашем регионе.");
        }

        if (msuId != null && educationalOrganizationId != null
                && !educationalOrganizationRepository.existsByIdAndMsuId(educationalOrganizationId, msuId)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Выбранная образовательная организация не относится к указанному МСУ."
            );
        }
    }

    private void addTerritorialFilters(
            jakarta.persistence.criteria.Root<User> root,
            jakarta.persistence.criteria.CriteriaBuilder cb,
            List<Predicate> predicates,
            Long msuId,
            Long educationalOrganizationId
    ) {
        if (msuId != null) {
            var directMsu = root.join("msu", JoinType.LEFT);
            var organization = root.join("educationalOrganization", JoinType.LEFT);
            var organizationMsu = organization.join("msu", JoinType.LEFT);

            predicates.add(cb.or(
                    cb.equal(directMsu.get("id"), msuId),
                    cb.equal(organizationMsu.get("id"), msuId)
            ));
        }

        if (educationalOrganizationId != null) {
            predicates.add(cb.equal(
                    root.get("educationalOrganization").get("id"),
                    educationalOrganizationId
            ));
        }
    }

    private void validateUserListScope(User actor, RoleCode actorRole) {
        if (actorRole == null) {
            throw forbidden("Для пользователя не определена роль.");
        }

        switch (actorRole) {
            case REGION_ADMIN -> {
                if (actor.getRegion() == null) {
                    throw forbidden("Для администратора не определён регион.");
                }
            }
            case MSU_ADMIN -> {
                if (actor.getMsu() == null) {
                    throw forbidden("Для администратора не определено МСУ.");
                }
            }
            case OO_ADMIN -> {
                if (actor.getEducationalOrganization() == null) {
                    throw forbidden("Для администратора не определена образовательная организация.");
                }
            }
            default -> throw new AccessDeniedException(
                    "Недостаточно прав для просмотра списка пользователей."
            );
        }
    }

    public boolean hasActivePasswordResetRequest(Long userId) {
        return notificationRepository.existsByActor_IdAndTypeAndRelatedEntityType(
                userId,
                NotificationType.PASSWORD_RESET_REQUEST,
                PASSWORD_RESET_REQUEST_ENTITY
        );
    }

    private List<Long> findPasswordResetRequestUserIds(Long administratorId) {
        return notificationRepository
                .findAllByRecipient_IdAndTypeAndRelatedEntityType(
                        administratorId,
                        NotificationType.PASSWORD_RESET_REQUEST,
                        PASSWORD_RESET_REQUEST_ENTITY
                )
                .stream()
                .filter(notification -> notification.getActor() != null)
                .map(notification -> notification.getActor().getId())
                .distinct()
                .toList();
    }

    private void addSearchPredicate(
            jakarta.persistence.criteria.Root<User> root,
            jakarta.persistence.criteria.CriteriaBuilder cb,
            List<Predicate> predicates,
            String search
    ) {
        if (search == null || search.isBlank()) {
            return;
        }

        String normalized = search.trim().replaceAll("\\s+", " ").toLowerCase();
        String pattern = "%" + escapeLikePattern(normalized) + "%";

        var email = cb.lower(root.get("email"));
        var lastNameFirst = cb.lower(cb.concat(
                cb.concat(root.get("lastName"), " "),
                cb.concat(
                        cb.concat(root.get("firstName"), " "),
                        cb.coalesce(root.get("middleName"), "")
                )
        ));
        var firstNameLast = cb.lower(cb.concat(
                cb.concat(root.get("firstName"), " "),
                cb.concat(
                        cb.concat(root.get("lastName"), " "),
                        cb.coalesce(root.get("middleName"), "")
                )
        ));

        predicates.add(cb.or(
                cb.like(email, pattern, '\\'),
                cb.like(lastNameFirst, pattern, '\\'),
                cb.like(firstNameLast, pattern, '\\')
        ));
    }

    private void addOptionalFilters(
            jakarta.persistence.criteria.Root<User> root,
            jakarta.persistence.criteria.CriteriaBuilder cb,
            List<Predicate> predicates,
            RoleCode role,
            AccountStatus status,
            Boolean blocked
    ) {
        if (role != null) {
            predicates.add(cb.equal(root.get("role").get("code"), role));
        }
        if (status != null) {
            predicates.add(cb.equal(root.get("accountStatus"), status));
        }
        if (blocked != null) {
            predicates.add(cb.equal(root.get("blocked"), blocked));
        }
    }

    private void addAdministratorScope(
            jakarta.persistence.criteria.Root<User> root,
            jakarta.persistence.criteria.CriteriaBuilder cb,
            List<Predicate> predicates,
            User actor,
            RoleCode actorRole,
            boolean passwordResetRequestsOnly
    ) {
        switch (actorRole) {
            case REGION_ADMIN -> addRegionAdministratorScope(root, cb, predicates, actor, passwordResetRequestsOnly);
            case MSU_ADMIN -> addMsuAdministratorScope(root, cb, predicates, actor);
            case OO_ADMIN -> addOrganizationAdministratorScope(root, cb, predicates, actor);
            default -> throw new AccessDeniedException(
                    "Недостаточно прав для просмотра списка пользователей."
            );
        }
    }

    private void addRegionAdministratorScope(
            jakarta.persistence.criteria.Root<User> root,
            jakarta.persistence.criteria.CriteriaBuilder cb,
            List<Predicate> predicates,
            User actor,
            boolean passwordResetRequestsOnly
    ) {
        predicates.add(cb.equal(root.get("region").get("id"), actor.getRegion().getId()));

        if (passwordResetRequestsOnly) {
            predicates.add(root.get("role").get("code").in(RoleCode.REGION_ADMIN, MSU_ADMIN, OO_ADMIN));
            return;
        }

        // Региональный администратор видит все роли и статусы в своём регионе.
    }

    private void addMsuAdministratorScope(
            jakarta.persistence.criteria.Root<User> root,
            jakarta.persistence.criteria.CriteriaBuilder cb,
            List<Predicate> predicates,
            User actor
    ) {
        Long msuId = actor.getMsu().getId();

        // У пользователя МСУ может быть задано напрямую или через ОО.
        var directMsu = root.join("msu", JoinType.LEFT);
        var organization = root.join("educationalOrganization", JoinType.LEFT);
        var organizationMsu = organization.join("msu", JoinType.LEFT);

        predicates.add(cb.or(
                cb.equal(directMsu.get("id"), msuId),
                cb.equal(organizationMsu.get("id"), msuId)
        ));
        predicates.add(root.get("role").get("code").in(OO_ADMIN, RoleCode.MENTOR));
    }

    private void addOrganizationAdministratorScope(
            jakarta.persistence.criteria.Root<User> root,
            jakarta.persistence.criteria.CriteriaBuilder cb,
            List<Predicate> predicates,
            User actor
    ) {
        predicates.add(cb.equal(
                root.get("educationalOrganization").get("id"),
                actor.getEducationalOrganization().getId()
        ));
        predicates.add(cb.equal(root.get("role").get("code"), RoleCode.MENTEE));
    }

    // -------------------------------------------------------------------------
    // Изменение роли региональным администратором
    // -------------------------------------------------------------------------

    @Transactional
    public User changeUserRole(Long actorId, Long targetId, ChangeUserRoleRequest request) {
        User actor = getUser(actorId);
        requireActiveAdministrator(actor);

        if (roleOf(actor) != RoleCode.REGION_ADMIN) {
            throw forbidden("Изменять роли пользователей может только региональный администратор.");
        }

        User target = userRepository.findByIdForUpdate(targetId)
                .orElseThrow(() -> notFound("Пользователь не найден: " + targetId));

        if (isSameUser(actor, target)) {
            throw forbidden("Нельзя изменять собственную роль.");
        }
        if (!sameRegion(actor, target)) {
            throw forbidden("Нельзя изменять роль пользователя из другого региона.");
        }
        if (request == null || request.role() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Необходимо выбрать новую роль.");
        }
        if (roleOf(target) == request.role()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Пользователь уже имеет выбранную роль.");
        }

        List<MentorshipStatus> activeStatuses = List.of(MentorshipStatus.PENDING, MentorshipStatus.ACCEPTED);
        boolean hasActiveMentorship = mentorshipRepository.existsByMentee_IdAndStatusIn(targetId, activeStatuses)
                || mentorshipRepository.countByMentor_IdAndStatus(targetId, MentorshipStatus.PENDING) > 0
                || mentorshipRepository.countByMentor_IdAndStatus(targetId, MentorshipStatus.ACCEPTED) > 0;
        if (hasActiveMentorship) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Нельзя изменить роль: у пользователя есть ожидающая или действующая наставническая пара.");
        }

        Role newRole = roleRepository.findByCode(request.role())
                .orElseThrow(() -> notFound("Роль не найдена: " + request.role()));

        Msu msu = null;
        EducationalOrganization organization = null;
        switch (request.role()) {
            case REGION_ADMIN -> {
                if (request.msuId() != null || request.educationalOrganizationId() != null) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Для регионального администратора организационная привязка не требуется.");
                }
                if (roleOf(target) != RoleCode.REGION_ADMIN) {
                    long count = userRepository.countByRegion_IdAndRole_CodeAndAccountStatusIn(
                            actor.getRegion().getId(), RoleCode.REGION_ADMIN,
                            List.of(AccountStatus.PENDING, AccountStatus.ACCEPTED));
                    if (count >= 3) {
                        throw new ResponseStatusException(HttpStatus.CONFLICT,
                                "В регионе уже зарегистрированы три региональных администратора.");
                    }
                }
            }
            case MSU_ADMIN -> {
                if (request.msuId() == null || request.educationalOrganizationId() != null) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Для администратора МСУ необходимо выбрать МСУ.");
                }
                msu = msuRepository.findByIdForUpdate(request.msuId())
                        .orElseThrow(() -> notFound("МСУ не найдено: " + request.msuId()));
                if (msu.getRegion() == null || !actor.getRegion().getId().equals(msu.getRegion().getId())) {
                    throw forbidden("Выбранное МСУ не относится к вашему региону.");
                }
                if (userRepository.existsByRoleCodeAndMsuIdAndAccountStatusIn(
                        RoleCode.MSU_ADMIN, msu.getId(),
                        List.of(AccountStatus.PENDING, AccountStatus.ACCEPTED))) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Для выбранного МСУ уже существует заявка или подтверждённый администратор.");
                }
            }
            case OO_ADMIN, MENTOR, MENTEE -> {
                if (request.educationalOrganizationId() == null || request.msuId() != null) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Для выбранной роли необходимо выбрать образовательную организацию.");
                }
                EducationalOrganization organizationSnapshot = educationalOrganizationRepository
                        .findByIdWithMsu(request.educationalOrganizationId())
                        .orElseThrow(() -> notFound("Образовательная организация не найдена: "
                                + request.educationalOrganizationId()));
                Long organizationMsuId = organizationSnapshot.getMsu().getId();
                organization = educationalOrganizationRepository
                        .findByIdAndMsuIdForUpdate(request.educationalOrganizationId(), organizationMsuId)
                        .orElseThrow(() -> notFound("Образовательная организация не найдена: "
                                + request.educationalOrganizationId()));
                msu = organization.getMsu();
                if (msu == null || msu.getRegion() == null
                        || !actor.getRegion().getId().equals(msu.getRegion().getId())) {
                    throw forbidden("Выбранная образовательная организация не относится к вашему региону.");
                }
                if (request.role() == RoleCode.OO_ADMIN
                        && userRepository.existsByRoleCodeAndEducationalOrganizationIdAndAccountStatusIn(
                                RoleCode.OO_ADMIN, organization.getId(),
                                List.of(AccountStatus.PENDING, AccountStatus.ACCEPTED))) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Для выбранной образовательной организации уже существует заявка или подтверждённый администратор.");
                }
            }
        }

        RoleCode oldRole = roleOf(target);
        target.setRole(newRole);
        target.setRegion(actor.getRegion());
        target.setMsu(msu);
        target.setEducationalOrganization(organization);

        User saved = userRepository.save(target);
        if (request.role() == RoleCode.MENTOR) {
            mentorParticipationService.ensureParticipationForNotCompletedYears(saved);
        }

        UserAuditLog auditLog = new UserAuditLog();
        auditLog.setUser(saved);
        auditLog.setActor(actor);
        auditLog.setAction("ROLE_CHANGED");
        auditLog.setOldAccountStatus(saved.getAccountStatus());
        auditLog.setNewAccountStatus(saved.getAccountStatus());
        auditLog.setOldIsBlocked(saved.isBlocked());
        auditLog.setNewIsBlocked(saved.isBlocked());
        auditLog.setComment("Роль изменена: " + oldRole + " → " + request.role());
        auditLog.setSource(AuditSource.USER);
        userAuditLogRepository.save(auditLog);

        refreshTokenService.revokeAllForUser(saved.getId());
        return getUser(saved.getId());
    }

    // -------------------------------------------------------------------------
    // Физическое удаление учётной записи региональным администратором
    // -------------------------------------------------------------------------

    @Transactional
    public void deleteUser(Long actorId, Long targetId) {
        User actor = getUser(actorId);
        requireActiveAdministrator(actor);

        if (roleOf(actor) != RoleCode.REGION_ADMIN) {
            throw forbidden("Удалять учётные записи может только региональный администратор.");
        }

        User target = userRepository.findByIdForUpdate(targetId)
                .orElseThrow(() -> notFound("Пользователь не найден: " + targetId));

        if (isSameUser(actor, target)) {
            throw forbidden("Нельзя удалить собственную учётную запись.");
        }

        if (!sameRegion(actor, target)) {
            throw forbidden("Нельзя удалить пользователя из другого региона.");
        }

        RoleCode targetRole = roleOf(target);

        // При удалении наставника или наставляемого связанные пары и их ИПН
        // удаляются каскадно на уровне БД. Для остальных ролей сохраняем
        // прежнюю защиту от удаления пользователя, участвующего в паре.
        if (targetRole != RoleCode.MENTOR
                && targetRole != RoleCode.MENTEE
                && mentorshipRepository.existsAnyByUserId(target.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Невозможно удалить пользователя: он связан с наставнической парой. " +
                            "Для удаления связанных пар необходимо удалить учётную запись наставника или наставляемого."
            );
        }

        try {
            userRepository.delete(target);
            userRepository.flush();
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Нельзя удалить учётную запись: с пользователем связаны данные. Сначала необходимо завершить или удалить связанные записи.",
                    exception
            );
        }
    }

    // -------------------------------------------------------------------------
    // Сброс пароля
    // -------------------------------------------------------------------------

    @Transactional
    public void resetPassword(Long actorId, Long targetId) {
        User actor = getUser(actorId);
        User target = getUser(targetId);

        requireActiveAdministrator(actor);

        if (!hasPasswordResetScope(actor, target)) {
            throw forbidden("У вас нет прав на сброс пароля этого пользователя.");
        }

        if (target.getAccountStatus() != AccountStatus.ACCEPTED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Сбрасывать пароль можно только подтверждённым пользователям."
            );
        }

        AccountStatus oldStatus = target.getAccountStatus();
        boolean oldBlocked = target.isBlocked();

        target.setPasswordHash(passwordEncoder.encode(TEMPORARY_PASSWORD));
        target.setMustChangePassword(true);
        userRepository.save(target);

        // Старые refresh-токены больше не должны давать доступ.
        refreshTokenService.revokeAllForUser(target.getId());

        saveAudit(
                target,
                actor,
                "PASSWORD_RESET",
                oldStatus,
                oldStatus,
                oldBlocked,
                oldBlocked
        );

        // Закрываем активную заявку на сброс пароля пользователя.
        notificationRepository.deleteByActor_IdAndTypeAndRelatedEntityType(
                target.getId(),
                NotificationType.PASSWORD_RESET_REQUEST,
                PASSWORD_RESET_REQUEST_ENTITY
        );
    }

    /**
     * REGION_ADMIN -> REGION_ADMIN, MSU_ADMIN, OO_ADMIN своего региона;
     * MSU_ADMIN -> OO_ADMIN и MENTOR своего МСУ;
     * OO_ADMIN -> MENTEE своей организации.
     */
    private boolean hasPasswordResetScope(User actor, User target) {
        if (isSameUser(actor, target)) {
            return false;
        }

        RoleCode actorRole = roleOf(actor);
        RoleCode targetRole = roleOf(target);

        if (actorRole == null || targetRole == null) {
            return false;
        }

        return switch (actorRole) {
            case REGION_ADMIN -> sameRegion(actor, target)
                    && (targetRole == RoleCode.REGION_ADMIN
                    || targetRole == MSU_ADMIN
                    || targetRole == OO_ADMIN
                    || targetRole == RoleCode.MENTOR
                    || targetRole == RoleCode.MENTEE);
            case MSU_ADMIN -> sameMsu(actor, target)
                    && (targetRole == OO_ADMIN || targetRole == RoleCode.MENTOR);
            case OO_ADMIN -> sameOrganization(actor, target)
                    && targetRole == RoleCode.MENTEE;
            default -> false;
        };
    }

    // -------------------------------------------------------------------------
    // Просмотр профиля и истории
    // -------------------------------------------------------------------------

    public UserProfileResponse getUserProfile(Long actorId, Long targetId) {
        User actor = getUser(actorId);
        User target = getUser(targetId);

        requireActiveAdministrator(actor);

        if (!hasProfileViewScope(actor, target)) {
            throw forbidden("У вас нет доступа к профилю этого пользователя.");
        }

        List<ProfileValueResponse> profileValues =
                profileValueService.getAllForUser(target.getId());

        String currentAcademicYearName = null;
        Boolean currentYearMentorParticipation = null;

        if (roleOf(actor) == RoleCode.REGION_ADMIN && roleOf(target) == RoleCode.MENTOR) {
            AcademicYear currentAcademicYear = academicYearRepository.findByDate(LocalDate.now(clock))
                    .orElse(null);

            if (currentAcademicYear != null) {
                currentAcademicYearName = currentAcademicYear.getName();
                currentYearMentorParticipation = mentorParticipationRepository
                        .findByMentorIdAndAcademicYearId(target.getId(), currentAcademicYear.getId())
                        .map(participation -> participation.isParticipated())
                        .orElse(false);
            }
        }

        return UserProfileResponse.from(
                target,
                profileValues,
                currentAcademicYearName,
                currentYearMentorParticipation
        );
    }

    public List<AdminUserAuditLogResponse> getUserAuditHistory(Long actorId, Long targetId) {
        User actor = getUser(actorId);
        User target = getUser(targetId);

        requireActiveAdministrator(actor);

        if (!hasProfileViewScope(actor, target)) {
            throw forbidden("У вас нет доступа к истории действий этого пользователя.");
        }

        return userAuditLogRepository
                .findAllByUser_IdOrderByCreatedAtDescIdDesc(targetId)
                .stream()
                .map(AdminUserAuditLogResponse::from)
                .toList();
    }

    private boolean hasProfileViewScope(User actor, User target) {
        if (isSameUser(actor, target)) {
            return false;
        }

        RoleCode actorRole = roleOf(actor);
        RoleCode targetRole = roleOf(target);

        if (actorRole == null || targetRole == null) {
            return false;
        }

        return switch (actorRole) {
            case REGION_ADMIN -> sameRegion(actor, target);
            case MSU_ADMIN -> sameMsu(actor, target)
                    && (targetRole == OO_ADMIN || targetRole == RoleCode.MENTOR);
            case OO_ADMIN -> sameOrganization(actor, target)
                    && targetRole == RoleCode.MENTEE;
            default -> false;
        };
    }

    // -------------------------------------------------------------------------
    // Блокировка аккаунта
    // -------------------------------------------------------------------------

    @Transactional
    public User blockUser(Long actorId, Long targetId) {
        return changeBlockedStatus(actorId, targetId, true);
    }

    @Transactional
    public User unblockUser(Long actorId, Long targetId) {
        return changeBlockedStatus(actorId, targetId, false);
    }

    private User changeBlockedStatus(Long actorId, Long targetId, boolean newBlockedStatus) {
        User actor = getUser(actorId);
        User target = getUser(targetId);

        requireActiveAdministrator(actor);

        if (isSameUser(actor, target)) {
            throw forbidden("Нельзя изменять статус блокировки собственного аккаунта.");
        }

        if (target.getAccountStatus() != AccountStatus.ACCEPTED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Блокировать или разблокировать можно только подтверждённый аккаунт."
            );
        }

        if (!hasBlockScope(actor, target)) {
            throw forbidden("У вас нет прав на управление блокировкой этого пользователя.");
        }

        boolean oldBlockedStatus = target.isBlocked();
        if (oldBlockedStatus == newBlockedStatus) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    newBlockedStatus ? "Аккаунт уже заблокирован." : "Аккаунт уже разблокирован."
            );
        }

        target.setBlocked(newBlockedStatus);
        User saved = userRepository.save(target);

        if (!newBlockedStatus) {
            mentorParticipationService.ensureParticipationForNotCompletedYears(saved);
        }

        saveAudit(
                saved,
                actor,
                newBlockedStatus ? "ACCOUNT_BLOCKED" : "ACCOUNT_UNBLOCKED",
                saved.getAccountStatus(),
                saved.getAccountStatus(),
                oldBlockedStatus,
                newBlockedStatus
        );

        return getUser(saved.getId());
    }

    /**
     * Область управления административными заявками.
     * Наставники и наставляемые не включаются в это правило.
     */
    private boolean hasManagementScope(User actor, User target) {
        RoleCode actorRole = roleOf(actor);
        RoleCode targetRole = roleOf(target);

        if (actorRole == null || targetRole == null) {
            return false;
        }

        return switch (actorRole) {
            case REGION_ADMIN -> sameRegion(actor, target)
                    && (targetRole == RoleCode.REGION_ADMIN
                    || targetRole == MSU_ADMIN
                    || targetRole == OO_ADMIN);
            case MSU_ADMIN -> sameMsu(actor, target)
                    && (targetRole == OO_ADMIN || targetRole == RoleCode.MENTOR);
            case OO_ADMIN -> sameOrganization(actor, target)
                    && targetRole == RoleCode.MENTEE;
            default -> false;
        };
    }

    /**
     * Региональный администратор может блокировать и разблокировать
     * все учётные записи своего региона, кроме собственной.
     */
    private boolean hasBlockScope(User actor, User target) {
        RoleCode actorRole = roleOf(actor);
        RoleCode targetRole = roleOf(target);

        if (actorRole == null || targetRole == null) {
            return false;
        }

        return switch (actorRole) {
            case REGION_ADMIN -> sameRegion(actor, target)
                    && (targetRole == RoleCode.REGION_ADMIN
                    || targetRole == MSU_ADMIN
                    || targetRole == OO_ADMIN
                    || targetRole == RoleCode.MENTOR
                    || targetRole == RoleCode.MENTEE);
            case MSU_ADMIN -> sameMsu(actor, target)
                    && (targetRole == OO_ADMIN || targetRole == RoleCode.MENTOR);
            case OO_ADMIN -> sameOrganization(actor, target)
                    && targetRole == RoleCode.MENTEE;
            default -> false;
        };
    }

    // -------------------------------------------------------------------------
    // Общие проверки и аудит
    // -------------------------------------------------------------------------

    private void requireActiveAdministrator(User user) {
        if (!isActiveAdministrator(user)) {
            throw forbidden("У вас нет прав на выполнение этой операции.");
        }
    }

    private boolean isActiveAdministrator(User user) {
        RoleCode role = roleOf(user);
        return user != null
                && user.getAccountStatus() == AccountStatus.ACCEPTED
                && !user.isBlocked()
                && (role == RoleCode.REGION_ADMIN
                || role == MSU_ADMIN
                || role == OO_ADMIN);
    }

    private boolean sameRegion(User actor, User target) {
        return actor.getRegion() != null
                && target.getRegion() != null
                && actor.getRegion().getId().equals(target.getRegion().getId());
    }

    private boolean sameMsu(User actor, User target) {
        if (actor.getMsu() == null) {
            return false;
        }

        Long actorMsuId = actor.getMsu().getId();

        boolean directMatch = target.getMsu() != null
                && actorMsuId.equals(target.getMsu().getId());

        boolean organizationMatch = target.getEducationalOrganization() != null
                && target.getEducationalOrganization().getMsu() != null
                && actorMsuId.equals(target.getEducationalOrganization().getMsu().getId());

        return directMatch || organizationMatch;
    }

    private boolean sameOrganization(User actor, User target) {
        return actor.getEducationalOrganization() != null
                && target.getEducationalOrganization() != null
                && actor.getEducationalOrganization().getId()
                        .equals(target.getEducationalOrganization().getId());
    }

    private RoleCode roleOf(User user) {
        return user == null || user.getRole() == null
                ? null
                : user.getRole().getCode();
    }

    private boolean isSameUser(User first, User second) {
        return first != null
                && second != null
                && first.getId() != null
                && first.getId().equals(second.getId());
    }

    private void saveAudit(
            User target,
            User actor,
            String action,
            AccountStatus oldStatus,
            AccountStatus newStatus,
            boolean oldBlocked,
            boolean newBlocked
    ) {
        UserAuditLog auditLog = new UserAuditLog();
        auditLog.setUser(target);
        auditLog.setActor(actor);
        auditLog.setAction(action);
        auditLog.setOldAccountStatus(oldStatus);
        auditLog.setNewAccountStatus(newStatus);
        auditLog.setOldIsBlocked(oldBlocked);
        auditLog.setNewIsBlocked(newBlocked);
        auditLog.setSource(AuditSource.USER);
        userAuditLogRepository.save(auditLog);
    }

    private User getUser(Long id) {
        return userRepository.findByIdWithOrganizationContext(id)
                .orElseThrow(() -> notFound("Пользователь не найден: " + id));
    }

    private String escapeLikePattern(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }

    private ResponseStatusException forbidden(String message) {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, message);
    }

    private ResponseStatusException notFound(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }
}

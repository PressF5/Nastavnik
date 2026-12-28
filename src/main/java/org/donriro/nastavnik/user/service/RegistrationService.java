package org.donriro.nastavnik.user.service;

import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.organization.educationalorganization.entity.EducationalOrganization;
import org.donriro.nastavnik.organization.educationalorganization.repository.EducationalOrganizationRepository;
import org.donriro.nastavnik.organization.msu.entity.Msu;
import org.donriro.nastavnik.organization.msu.repository.MsuRepository;
import org.donriro.nastavnik.organization.region.entity.Region;
import org.donriro.nastavnik.organization.region.repository.RegionRepository;
import org.donriro.nastavnik.user.dto.request.RegistrationRequest;
import org.donriro.nastavnik.user.entity.Role;
import org.donriro.nastavnik.user.entity.User;
import org.donriro.nastavnik.user.exception.*;
import org.donriro.nastavnik.user.repository.RoleRepository;
import org.donriro.nastavnik.user.repository.UserRepository;
import org.donriro.nastavnik.user.role.RoleCode;
import org.donriro.nastavnik.user.status.AccountStatus;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RegistrationService {

    private static final List<AccountStatus> ACTIVE_ADMIN_STATUSES = List.of(AccountStatus.PENDING, AccountStatus.ACCEPTED);

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final MsuRepository msuRepository;
    private final EducationalOrganizationRepository educationalOrganizationRepository;
    private final PasswordEncoder passwordEncoder;
    private final RegionRepository regionRepository;

    @Transactional
    public User register(RegistrationRequest request) {
        if (!Boolean.TRUE.equals(request.personalDataConsentAccepted())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Для регистрации необходимо принять согласие на обработку персональных данных.");
        }
        checkRegionInitialized();

        RoleCode roleCode = request.role();
        Role role = getRole(roleCode);

        String normalizedEmail = normalizeEmail(request.email());
        checkEmailUniqueness(normalizedEmail);

        return switch (roleCode) {
            case REGION_ADMIN -> registerRegionAdmin(request, normalizedEmail, role);
            case MSU_ADMIN -> registerMsuAdmin(request, normalizedEmail, role);
            case OO_ADMIN -> registerOoAdmin(request, normalizedEmail, role);
            case MENTOR -> registerMentor(request, normalizedEmail, role);
            case MENTEE -> registerMentee(request, normalizedEmail, role);
        };
    }

    private User registerRegionAdmin(RegistrationRequest request, String email, Role role) {
        Region region = regionRepository.findFirstByOrderByIdAsc()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                        "Регион ещё не создан. Обратитесь к первому региональному администратору."));

        long currentCount = userRepository.countByRegion_IdAndRole_CodeAndAccountStatusIn(
                region.getId(), RoleCode.REGION_ADMIN, ACTIVE_ADMIN_STATUSES);

        if (currentCount >= 3) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "В регионе уже зарегистрированы три региональных администратора.");
        }

        return userRepository.save(buildUser(request, email, role, region, null, null));
    }

    private void checkRegionInitialized() {
        if (!userRepository.existsByRoleCode(RoleCode.REGION_ADMIN)) {
            throw new RegionNotInitializedException("Регистрация пользователей недоступна до создания регионального администратора.");
        }
    }

    private User registerMsuAdmin(RegistrationRequest request, String email, Role role) {
        Msu msu = msuRepository.findByIdForUpdate(request.msuId())
                .orElseThrow(() -> new MsuNotFoundException("МСУ не найдено: " + request.msuId()));
        checkMsuAdminUniqueness(msu);
        return userRepository.save(buildUser(request, email, role, msu.getRegion(), msu, null));
    }

    private User registerOoAdmin(RegistrationRequest request, String email, Role role) {
        EducationalOrganization organization = educationalOrganizationRepository
                .findByIdAndMsuIdForUpdate(request.educationalOrganizationId(), request.msuId())
                .orElseThrow(() -> new EducationalOrganizationNotFoundException(
                        "Образовательная организация не найдена или не принадлежит указанному МСУ."));
        checkOoAdminUniqueness(organization);
        Msu msu = organization.getMsu();
        return userRepository.save(buildUser(request, email, role, msu.getRegion(), msu, organization));
    }

    private User registerMentor(RegistrationRequest request, String email, Role role) {
        EducationalOrganization organization = getEducationalOrganization(request.educationalOrganizationId(), request.msuId());
        Msu msu = organization.getMsu();
        return userRepository.save(buildUser(request, email, role, msu.getRegion(), msu, organization));
    }

    private User registerMentee(RegistrationRequest request, String email, Role role) {
        EducationalOrganization organization = getEducationalOrganization(request.educationalOrganizationId(), request.msuId());
        Msu msu = organization.getMsu();
        return userRepository.save(buildUser(request, email, role, msu.getRegion(), msu, organization));
    }

    private User buildUser(RegistrationRequest request, String email, Role role, Region region, Msu msu,
                           EducationalOrganization educationalOrganization) {
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setFirstName(request.firstName().trim());
        user.setLastName(request.lastName().trim());

        String middleName = request.middleName();
        if (middleName != null && !middleName.isBlank()) {
            user.setMiddleName(middleName.trim());
        }

        String position = request.position();
        if (position != null && !position.isBlank()) {
            user.setPosition(position.trim());
        }

        user.setBirthDate(request.birthDate());
        user.setRegion(region);
        user.setMsu(msu);
        user.setEducationalOrganization(educationalOrganization);
        user.setRole(role);
        user.setAccountStatus(AccountStatus.PENDING);
        user.setBlocked(false);
        user.setPersonalDataConsentGiven(true);
        user.setPersonalDataConsentAt(Instant.now());
        user.setPersonalDataConsentVersion(PersonalDataConsentService.CURRENT_VERSION);
        return user;
    }

    private void checkEmailUniqueness(String email) {
        if (userRepository.existsByEmail(email)) {
            throw new EmailAlreadyExistsException("Пользователь с таким email уже зарегистрирован.");
        }
    }

    private void checkMsuAdminUniqueness(Msu msu) {
        boolean exists = userRepository.existsByRoleCodeAndMsuIdAndAccountStatusIn(
                RoleCode.MSU_ADMIN, msu.getId(), ACTIVE_ADMIN_STATUSES);
        if (exists) {
            throw new AdministratorAlreadyExistsException(
                    "Для данного МСУ уже существует заявка администратора в статусе PENDING или ACCEPTED.");
        }
    }

    private void checkOoAdminUniqueness(EducationalOrganization organization) {
        boolean exists = userRepository.existsByRoleCodeAndEducationalOrganizationIdAndAccountStatusIn(
                RoleCode.OO_ADMIN, organization.getId(), ACTIVE_ADMIN_STATUSES);
        if (exists) {
            throw new AdministratorAlreadyExistsException(
                    "Для данной образовательной организации уже существует заявка администратора в статусе PENDING или ACCEPTED.");
        }
    }

    private Role getRole(RoleCode roleCode) {
        return roleRepository.findByCode(roleCode)
                .orElseThrow(() -> new RoleNotFoundException("Роль не найдена: " + roleCode));
    }

    private Msu getMsu(Long msuId) {
        return msuRepository.findById(msuId)
                .orElseThrow(() -> new MsuNotFoundException("МСУ не найдено: " + msuId));
    }

    private EducationalOrganization getEducationalOrganization(Long educationalOrganizationId, Long msuId) {
        EducationalOrganization organization = educationalOrganizationRepository.findById(educationalOrganizationId)
                .orElseThrow(() -> new EducationalOrganizationNotFoundException(
                        "Образовательная организация не найдена: " + educationalOrganizationId));

        if (!organization.getMsu().getId().equals(msuId)) {
            throw new InvalidRegistrationScopeException("Образовательная организация не принадлежит указанному МСУ.");
        }
        return organization;
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
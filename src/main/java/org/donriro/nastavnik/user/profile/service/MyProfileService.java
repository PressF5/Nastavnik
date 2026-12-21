package org.donriro.nastavnik.user.profile.service;

import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.security.principal.CustomUserDetails;
import org.donriro.nastavnik.security.service.RefreshTokenService;
import org.donriro.nastavnik.user.entity.User;
import org.donriro.nastavnik.user.exception.InvalidCredentialsException;
import org.donriro.nastavnik.user.profile.dto.ChangeInitialPasswordRequest;
import org.donriro.nastavnik.user.profile.dto.ChangeMyPasswordRequest;
import org.donriro.nastavnik.user.profile.dto.MyProfileResponse;
import org.donriro.nastavnik.user.profile.dto.UpdateMyProfileRequest;
import org.donriro.nastavnik.user.repository.UserRepository;
import org.donriro.nastavnik.user.role.RoleCode;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MyProfileService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokenService;

    public MyProfileResponse getMyProfile(CustomUserDetails principal) {
        return MyProfileResponse.from(getUser(principal));
    }

    @Transactional
    public MyProfileResponse updateMyProfile(CustomUserDetails principal, UpdateMyProfileRequest request) {
        User user = getUser(principal);

        String normalizedEmail = request.email().trim().toLowerCase(java.util.Locale.ROOT);
        boolean emailChanged = !user.getEmail().equalsIgnoreCase(normalizedEmail);

        if (emailChanged && userRepository.existsByEmailAndIdNot(normalizedEmail, user.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Пользователь с таким email уже зарегистрирован.");
        }

        user.setFirstName(request.firstName().trim());
        user.setLastName(request.lastName().trim());
        String middleName = request.middleName();
        user.setMiddleName(middleName == null || middleName.isBlank() ? null : middleName.trim());
        user.setBirthDate(request.birthDate());
        user.setEmail(normalizedEmail);

        RoleCode role = user.getRole().getCode();
        if (requiresPosition(role)) {
            if (request.position() == null || request.position().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Укажите должность.");
            }
            user.setPosition(request.position().trim());
        }

        if (emailChanged) {
            refreshTokenService.revokeAllForUser(user.getId());
        }

        return MyProfileResponse.from(user);
    }

    private boolean requiresPosition(RoleCode role) {
        return role == RoleCode.OO_ADMIN || role == RoleCode.MENTOR || role == RoleCode.MENTEE;
    }

    @Transactional
    public void changeInitialPassword(CustomUserDetails principal, ChangeInitialPasswordRequest request) {
        User user = getUser(principal);

        if (!user.isMustChangePassword()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Для этой учётной записи обязательная смена пароля не установлена.");
        }
        if (!request.newPassword().equals(request.confirmPassword())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Новый пароль и подтверждение не совпадают.");
        }
        if (passwordEncoder.matches(request.newPassword(), user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Новый пароль должен отличаться от временного.");
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setMustChangePassword(false);
        refreshTokenService.revokeAllForUser(user.getId());
    }

    @Transactional
    public void changePassword(CustomUserDetails principal, ChangeMyPasswordRequest request) {
        User user = getUser(principal);

        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new InvalidCredentialsException("Неверный текущий пароль.");
        }
        if (passwordEncoder.matches(request.newPassword(), user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Новый пароль должен отличаться от текущего.");
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        refreshTokenService.revokeAllForUser(user.getId());
    }

    private User getUser(CustomUserDetails principal) {
        return userRepository.findById(principal.getUser().getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Пользователь не найден."));
    }
}
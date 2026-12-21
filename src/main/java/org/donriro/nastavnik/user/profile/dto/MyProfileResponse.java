package org.donriro.nastavnik.user.profile.dto;

import org.donriro.nastavnik.user.entity.User;
import org.donriro.nastavnik.user.role.RoleCode;
import org.donriro.nastavnik.user.status.AccountStatus;

import java.time.LocalDate;

public record MyProfileResponse(
        Long id,
        String email,
        String firstName,
        String lastName,
        String middleName,
        LocalDate birthDate,
        String position,
        RoleCode role,
        AccountStatus accountStatus
) {
    public static MyProfileResponse from(User user) {
        return new MyProfileResponse(
                user.getId(),
                user.getEmail(),
                user.getFirstName(),
                user.getLastName(),
                user.getMiddleName(),
                user.getBirthDate(),
                user.getPosition(),
                user.getRole().getCode(),
                user.getAccountStatus()
        );
    }
}
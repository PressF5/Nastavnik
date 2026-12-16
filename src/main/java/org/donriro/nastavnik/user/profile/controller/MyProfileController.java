package org.donriro.nastavnik.user.profile.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.security.principal.CustomUserDetails;
import org.donriro.nastavnik.user.profile.dto.ChangeInitialPasswordRequest;
import org.donriro.nastavnik.user.profile.dto.ChangeMyPasswordRequest;
import org.donriro.nastavnik.user.profile.dto.MyProfileResponse;
import org.donriro.nastavnik.user.profile.dto.UpdateMyProfileRequest;
import org.donriro.nastavnik.user.profile.service.MyProfileService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/users/me")
@RequiredArgsConstructor
public class MyProfileController {

    private static final String REFRESH_TOKEN_COOKIE = "refreshToken";

    private final MyProfileService myProfileService;

    @Value("${app.security.cookie.secure}")
    private boolean cookieSecure;

    @Value("${app.security.cookie.same-site}")
    private String cookieSameSite;

    @GetMapping
    public ResponseEntity<MyProfileResponse> getMyProfile(@AuthenticationPrincipal CustomUserDetails principal) {
        return ResponseEntity.ok(myProfileService.getMyProfile(principal));
    }

    @PutMapping
    public ResponseEntity<MyProfileResponse> updateMyProfile(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody UpdateMyProfileRequest request) {
        MyProfileResponse updatedProfile = myProfileService.updateMyProfile(principal, request);

        boolean emailChanged = !principal.getUsername().equalsIgnoreCase(updatedProfile.email());

        if (!emailChanged) {
            return ResponseEntity.ok(updatedProfile);
        }

        // После смены email пользователь должен авторизоваться заново.
        ResponseCookie clearCookie = ResponseCookie
                .from(REFRESH_TOKEN_COOKIE, "")
                .httpOnly(true)
                .secure(cookieSecure)
                .path("/api/auth")
                .maxAge(0)
                .sameSite(cookieSameSite)
                .build();

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, clearCookie.toString())
                .body(updatedProfile);
    }

    @PutMapping("/password")
    public ResponseEntity<Void> changePassword(@AuthenticationPrincipal CustomUserDetails principal, @Valid @RequestBody ChangeMyPasswordRequest request) {
        myProfileService.changePassword(principal, request);

        // Удаляем cookie, поскольку соответствующий refresh-токен отозван.
        ResponseCookie clearCookie = ResponseCookie
                .from(REFRESH_TOKEN_COOKIE, "")
                .httpOnly(true)
                .secure(cookieSecure)
                .path("/api/auth")
                .maxAge(0)
                .sameSite(cookieSameSite)
                .build();

        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, clearCookie.toString())
                .build();
    }

    @PutMapping("/password/initial")
    public ResponseEntity<Void> changeInitialPassword(@AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody ChangeInitialPasswordRequest request) {

        myProfileService.changeInitialPassword(principal, request);

        ResponseCookie clearCookie = ResponseCookie
                .from(REFRESH_TOKEN_COOKIE, "")
                .httpOnly(true)
                .secure(cookieSecure)
                .path("/api/auth")
                .maxAge(0)
                .sameSite(cookieSameSite)
                .build();

        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, clearCookie.toString())
                .build();
    }
}

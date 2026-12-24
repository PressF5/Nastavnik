package org.donriro.nastavnik.user.controller;

import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.security.principal.CustomUserDetails;
import org.donriro.nastavnik.user.service.PersonalDataConsentService;
import org.donriro.nastavnik.user.service.PersonalDataConsentService.ConsentStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/personal-data-consent")
@RequiredArgsConstructor
public class PersonalDataConsentController {

    private final PersonalDataConsentService consentService;

    @GetMapping("/status")
    public ResponseEntity<ConsentStatus> getStatus(
            @AuthenticationPrincipal CustomUserDetails principal) {
        return ResponseEntity.ok(consentService.getStatus(principal.getUser().getId()));
    }

    @PostMapping("/accept")
    public ResponseEntity<ConsentStatus> accept(
            @AuthenticationPrincipal CustomUserDetails principal) {
        return ResponseEntity.ok(consentService.accept(principal.getUser().getId()));
    }
}

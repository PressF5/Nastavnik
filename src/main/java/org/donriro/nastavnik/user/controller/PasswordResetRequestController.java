package org.donriro.nastavnik.user.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.user.dto.request.PasswordResetRequest;
import org.donriro.nastavnik.user.service.PasswordResetRequestService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/password-reset-requests")
@RequiredArgsConstructor
public class PasswordResetRequestController {

    private final PasswordResetRequestService passwordResetRequestService;

    @PostMapping
    public ResponseEntity<Void> submit(@Valid @RequestBody PasswordResetRequest request) {
        passwordResetRequestService.submit(request);
        return ResponseEntity.accepted().build();
    }
}
package org.donriro.nastavnik.program.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.program.dto.request.ReviewMentorshipProgramRequest;
import org.donriro.nastavnik.program.service.MentorshipProgramApprovalService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/mentorship-programs/{programId}")
public class MentorshipProgramApprovalController {

    private final MentorshipProgramApprovalService approvalService;

    /**
     * Наставник отправляет ППН на утверждение наставляемому.
     */
    @PostMapping("/submit-for-approval")
    @PreAuthorize("hasRole('MENTOR')")
    public ResponseEntity<Void> submitForMenteeApproval(@PathVariable Long programId) {
        approvalService.submitForMenteeApproval(programId);
        return ResponseEntity.noContent().build();
    }

    /**
     * Наставляемый утверждает ППН или возвращает её на доработку.
     */
    @PostMapping("/review")
    @PreAuthorize("hasRole('MENTEE')")
    public ResponseEntity<Void> reviewByMentee(@PathVariable Long programId, @Valid @RequestBody ReviewMentorshipProgramRequest request) {
        approvalService.reviewByMentee(programId, request);
        return ResponseEntity.noContent().build();
    }
}
package org.donriro.nastavnik.program.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.program.dto.request.CompleteMentorshipProgramRequest;
import org.donriro.nastavnik.program.dto.request.CreateMentorshipProgramRequest;
import org.donriro.nastavnik.program.dto.request.ReviewMentorshipProgramRequest;
import org.donriro.nastavnik.program.dto.request.UpdateMentorshipProgramRequest;
import org.donriro.nastavnik.program.dto.response.MentorshipProgramResponse;
import org.donriro.nastavnik.program.dto.response.ProgramApprovalResponse;
import org.donriro.nastavnik.program.dto.response.ProgramChangeHistoryResponse;
import org.donriro.nastavnik.program.service.MentorshipProgramService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class MentorshipProgramController {

    private final MentorshipProgramService programService;

    /**
     * Создаёт ППН для действующей пары наставничества.
     */
    @PostMapping("/api/mentor/mentorship-assignments/{mentorshipId}/program")
    @PreAuthorize("hasRole('MENTOR')")
    public ResponseEntity<MentorshipProgramResponse> create(@PathVariable Long mentorshipId, @Valid @RequestBody CreateMentorshipProgramRequest request) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(programService.create(mentorshipId, request));
    }

    /**
     * Возвращает ППН для наставника или наставляемого,
     * состоящего в указанной паре.
     */
    @GetMapping("/api/mentorship-assignments/{mentorshipId}/program")
    @PreAuthorize("hasAnyRole('MENTOR', 'MENTEE')")
    public ResponseEntity<MentorshipProgramResponse> getByMentorship(@PathVariable Long mentorshipId) {
        return ResponseEntity.ok(programService.getByMentorship(mentorshipId));
    }

    /**
     * Обновляет ППН и её этапы.
     */
    @PutMapping("/api/mentorship-programs/{programId}")
    @PreAuthorize("hasAnyRole('MENTOR', 'MENTEE')")
    public ResponseEntity<MentorshipProgramResponse> update(@PathVariable Long programId, @Valid @RequestBody UpdateMentorshipProgramRequest request) {
        return ResponseEntity.ok(programService.update(programId, request));
    }

    /**
     * Возвращает историю изменений ППН.
     */
    @GetMapping("/api/mentorship-programs/{programId}/history")
    @PreAuthorize("hasAnyRole('MENTOR', 'MENTEE')")
    public ResponseEntity<List<ProgramChangeHistoryResponse>> getHistory(@PathVariable Long programId) {
        return ResponseEntity.ok(programService.getHistory(programId));
    }

    /**
     * Завершает программу наставничества.
     */
    @PostMapping("/api/mentorship-programs/{programId}/complete")
    @PreAuthorize("hasRole('MENTOR')")
    public ResponseEntity<MentorshipProgramResponse> complete(@PathVariable Long programId, @Valid @RequestBody CompleteMentorshipProgramRequest request) {
        return ResponseEntity.ok(programService.complete(programId, request));
    }

    /**
     * Наставник утверждает ППН и отправляет её наставляемому.
     */
    @PostMapping("/api/mentorship-programs/{programId}/submit-for-approval")
    @PreAuthorize("hasRole('MENTOR')")
    public ResponseEntity<MentorshipProgramResponse> submitForApproval(@PathVariable Long programId) {
        return ResponseEntity.ok(programService.submitForMenteeApproval(programId));
    }

    /**
     * Наставляемый утверждает ППН или возвращает её на доработку.
     */
    @PostMapping("/api/mentorship-programs/{programId}/approval")
    @PreAuthorize("hasRole('MENTEE')")
    public ResponseEntity<MentorshipProgramResponse> review(@PathVariable Long programId, @Valid @RequestBody ReviewMentorshipProgramRequest request) {
        return ResponseEntity.ok(programService.reviewByMentee(programId, request));
    }

    /**
     * Возвращает историю согласований ППН.
     */
    @GetMapping("/api/mentorship-programs/{programId}/approvals")
    @PreAuthorize("hasAnyRole('MENTOR', 'MENTEE')")
    public ResponseEntity<List<ProgramApprovalResponse>> getApprovals(@PathVariable Long programId) {
        return ResponseEntity.ok(programService.getApprovals(programId));
    }
}
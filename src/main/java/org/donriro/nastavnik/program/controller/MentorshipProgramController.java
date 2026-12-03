package org.donriro.nastavnik.program.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.program.dto.request.CreateMentorshipProgramRequest;
import org.donriro.nastavnik.program.dto.response.MentorshipProgramResponse;
import org.donriro.nastavnik.program.service.MentorshipProgramService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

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
}
package org.donriro.nastavnik.mentorship.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.mentorship.dto.*;
import org.donriro.nastavnik.mentorship.service.MentorshipService;
import org.donriro.nastavnik.mentorship.status.MentorshipStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class MentorshipController {

    private final MentorshipService mentorshipService;

    @PostMapping("/api/admin/mentorship-assignments")
    @PreAuthorize("hasRole('OO_ADMIN')")
    public ResponseEntity<MentorshipResponse> createRequest(@Valid @RequestBody CreateMentorshipRequest request) {
        MentorshipResponse response = mentorshipService.createRequest(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/api/mentor/mentorship-assignments")
    @PreAuthorize("hasRole('MENTOR')")
    public ResponseEntity<List<MentorshipResponse>> getCurrentMentorRequests(@RequestParam(required = false) Long academicYearId) {
        return ResponseEntity.ok(mentorshipService.getCurrentMentorRequests(academicYearId));
    }


    @PatchMapping("/api/mentor/mentorship-assignments/{id}/decision")
    @PreAuthorize("hasRole('MENTOR')")
    public ResponseEntity<MentorshipResponse> decide(@PathVariable("id") Long mentorshipId, @Valid @RequestBody MentorshipDecisionRequest request) {
        return ResponseEntity.ok(mentorshipService.decide(mentorshipId, request));
    }

    @GetMapping("/api/mentor/mentees")
    @PreAuthorize("hasRole('MENTOR')")
    public ResponseEntity<List<MentorshipResponse>> getCurrentMentorMentees(@RequestParam(required = false) Long academicYearId) {
        return ResponseEntity.ok(mentorshipService.getCurrentMentorMentees(academicYearId));
    }

    /**
     * Полная история назначений текущего наставника.
     */
    @GetMapping("/api/mentor/mentees/history")
    @PreAuthorize("hasRole('MENTOR')")
    public ResponseEntity<List<MentorshipResponse>> getMentorMentorshipHistory() {
        return ResponseEntity.ok(mentorshipService.getMentorMentorshipHistory());
    }

    @GetMapping("/api/mentor/mentees/{menteeId}")
    @PreAuthorize("hasRole('MENTOR')")
    public ResponseEntity<MenteeProfileResponse> getMenteeProfile(@PathVariable Long menteeId, @RequestParam(required = false) Long academicYearId) {
        return ResponseEntity.ok(mentorshipService.getMenteeProfile(menteeId, academicYearId));
    }

    @PatchMapping("/api/mentor/mentorship-assignments/{id}/end")
    @PreAuthorize("hasRole('MENTOR')")
    public ResponseEntity<MentorshipResponse> endMentorship(@PathVariable("id") Long mentorshipId, @Valid @RequestBody EndMentorshipRequest request) {
        return ResponseEntity.ok(mentorshipService.endMentorship(mentorshipId, request));
    }

    /**
     * Список наставляемых, которым администратор ОО
     * может назначить наставника.
     */
    @GetMapping("/api/admin/mentees/available")
    @PreAuthorize("hasRole('OO_ADMIN')")
    public ResponseEntity<List<AvailableMenteeResponse>> getAvailableMentees() {
        return ResponseEntity.ok(mentorshipService.getAvailableMentees());
    }

    /**
     * Список назначений наставничества наставляемых текущей ОО.
     */
    @GetMapping("/api/admin/mentorship-assignments")
    @PreAuthorize("hasRole('OO_ADMIN')")
    public ResponseEntity<Page<MentorshipResponse>> getOrganizationMentorships(
            @RequestParam(required = false) Long academicYearId,
            @RequestParam(required = false) MentorshipStatus status,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "9") int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.clamp(size, 1, 50);

        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt"));

        return ResponseEntity.ok(
                mentorshipService.getOrganizationMentorships(academicYearId, status, search, pageable));
    }


    @GetMapping("/api/mentee/mentorship")
    @PreAuthorize("hasRole('MENTEE')")
    public ResponseEntity<MentorshipResponse> getCurrentMenteeMentorship(@RequestParam(required = false) Long academicYearId) {
        return mentorshipService.getCurrentMenteeMentorship(academicYearId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.<MentorshipResponse>noContent().build());
    }

    /**
     * Полная история назначений текущего наставляемого.
     */
    @GetMapping("/api/mentee/mentorships/history")
    @PreAuthorize("hasRole('MENTEE')")
    public ResponseEntity<List<MentorshipResponse>> getMenteeMentorshipHistory() {
        return ResponseEntity.ok(mentorshipService.getMenteeMentorshipHistory());
    }

    /**
     * Возвращает анкету наставника текущего наставляемого.
     */
    @GetMapping("/api/mentee/mentor")
    @PreAuthorize("hasRole('MENTEE')")
    public ResponseEntity<MentorProfileResponse> getCurrentMenteeMentorProfile(@RequestParam(required = false) Long academicYearId) {
        return ResponseEntity.ok(mentorshipService.getCurrentMenteeMentorProfile(academicYearId));
    }

    /**
     * История изменений назначения наставничества
     * в образовательной организации администратора.
     */
    @GetMapping("/api/admin/mentorship-assignments/{id}/history")
    @PreAuthorize("hasRole('OO_ADMIN')")
    public ResponseEntity<List<MentorshipAuditLogResponse>> getOrganizationMentorshipHistory(@PathVariable Long id) {
        return ResponseEntity.ok(mentorshipService.getOrganizationMentorshipHistory(id));
    }

    /**
     * Возвращает анкету наставляемого из ожидающей заявки.
     */
    @GetMapping("/api/mentor/mentorship-assignments/{id}/mentee-profile")
    @PreAuthorize("hasRole('MENTOR')")
    public ResponseEntity<MenteeProfileResponse> getPendingMenteeProfile(@PathVariable("id") Long mentorshipId) {
        return ResponseEntity.ok(mentorshipService.getPendingMenteeProfile(mentorshipId));
    }

    /**
     * Список наставников для ручного назначения.
     */
    @GetMapping("/api/admin/mentees/{menteeId}/mentors/manual")
    @PreAuthorize("hasRole('OO_ADMIN')")
    public ResponseEntity<List<AvailableMentorResponse>> getAvailableMentors(@PathVariable Long menteeId) {
        return ResponseEntity.ok(mentorshipService.getAvailableMentors(menteeId));
    }
}

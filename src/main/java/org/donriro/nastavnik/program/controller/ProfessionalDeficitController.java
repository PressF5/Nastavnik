package org.donriro.nastavnik.program.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.program.dto.request.ReviewProfessionalDeficitRequest;
import org.donriro.nastavnik.program.dto.request.SaveProfessionalDeficitRequest;
import org.donriro.nastavnik.program.dto.response.ProfessionalDeficitResponse;
import org.donriro.nastavnik.program.dto.response.ProfessionalDeficitReviewResponse;
import org.donriro.nastavnik.program.service.ProfessionalDeficitService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/mentorship-programs/{programId}/deficits")
@PreAuthorize("hasAnyRole('MENTOR', 'MENTEE')")
public class ProfessionalDeficitController {

    private final ProfessionalDeficitService deficitService;

    @GetMapping
    public ResponseEntity<List<ProfessionalDeficitResponse>> getAll(@PathVariable Long programId) {
        return ResponseEntity.ok(deficitService.getAll(programId));
    }

    @PostMapping
    public ResponseEntity<ProfessionalDeficitResponse> create(@PathVariable Long programId, @Valid @RequestBody SaveProfessionalDeficitRequest request) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(deficitService.create(programId, request));
    }

    @PutMapping("/{deficitId}")
    public ResponseEntity<ProfessionalDeficitResponse> update(@PathVariable Long programId, @PathVariable Long deficitId, @Valid @RequestBody SaveProfessionalDeficitRequest request) {
        return ResponseEntity.ok(deficitService.update(programId, deficitId, request));
    }

    @GetMapping("/{deficitId}/reviews")
    public ResponseEntity<List<ProfessionalDeficitReviewResponse>> getReviews(@PathVariable Long programId, @PathVariable Long deficitId) {
        return ResponseEntity.ok(deficitService.getReviews(programId, deficitId));
    }

    @PostMapping("/{deficitId}/review")
    @PreAuthorize("hasRole('MENTOR')")
    public ResponseEntity<ProfessionalDeficitResponse> review(@PathVariable Long programId, @PathVariable Long deficitId, @Valid @RequestBody ReviewProfessionalDeficitRequest request) {
        return ResponseEntity.ok(deficitService.review(programId, deficitId, request));
    }
}
package org.donriro.nastavnik.program.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.program.dto.request.CreateProgramTaskCommentRequest;
import org.donriro.nastavnik.program.dto.response.ProgramTaskCommentResponse;
import org.donriro.nastavnik.program.service.ProgramTaskCommentService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/mentorship-programs/{programId}/tasks/{taskId}/comments")
public class ProgramTaskCommentController {

    private final ProgramTaskCommentService commentService;

    /**
     * Возвращает историю комментариев задачи.
     */
    @GetMapping
    @PreAuthorize("hasAnyRole('MENTOR', 'MENTEE')")
    public ResponseEntity<List<ProgramTaskCommentResponse>> getAll(@PathVariable Long programId, @PathVariable Long taskId) {
        return ResponseEntity.ok(commentService.getAll(programId, taskId));
    }

    /**
     * Добавляет комментарий к задаче.
     */
    @PostMapping
    @PreAuthorize("hasAnyRole('MENTOR', 'MENTEE')")
    public ResponseEntity<ProgramTaskCommentResponse> create(@PathVariable Long programId, @PathVariable Long taskId, @Valid @RequestBody CreateProgramTaskCommentRequest request) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(commentService.create(programId, taskId, request));
    }
}
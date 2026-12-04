package org.donriro.nastavnik.program.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.program.dto.request.CreateProgramTaskRequest;
import org.donriro.nastavnik.program.dto.response.ProgramTaskResponse;
import org.donriro.nastavnik.program.service.ProgramTaskService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/mentorship-programs/{programId}")
public class ProgramTaskController {

    private final ProgramTaskService taskService;

    /**
     * Создаёт задачу в указанном этапе ППН.
     */
    @PostMapping("/stages/{stageId}/tasks")
    @PreAuthorize("hasRole('MENTOR')")
    public ResponseEntity<ProgramTaskResponse> create(@PathVariable Long programId, @PathVariable Long stageId, @Valid @RequestBody CreateProgramTaskRequest request) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(taskService.create(programId, stageId, request));
    }

    /**
     * Возвращает все задачи ППН.
     */
    @GetMapping("/tasks")
    @PreAuthorize("hasAnyRole('MENTOR', 'MENTEE')")
    public ResponseEntity<List<ProgramTaskResponse>> getAll(@PathVariable Long programId) {
        return ResponseEntity.ok(taskService.getAll(programId));
    }

    /**
     * Возвращает задачи конкретного этапа.
     */
    @GetMapping("/stages/{stageId}/tasks")
    @PreAuthorize("hasAnyRole('MENTOR', 'MENTEE')")
    public ResponseEntity<List<ProgramTaskResponse>> getByStage(@PathVariable Long programId, @PathVariable Long stageId) {
        return ResponseEntity.ok(taskService.getByStage(programId, stageId));
    }
}

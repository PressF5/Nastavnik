package org.donriro.nastavnik.program.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.program.dto.request.CreateProgramTaskRequest;
import org.donriro.nastavnik.program.dto.request.ReviewProgramTaskRequest;
import org.donriro.nastavnik.program.dto.request.UpdateProgramTaskRequest;
import org.donriro.nastavnik.program.dto.request.UpdateProgramTaskResultRequest;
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

    @PutMapping("/tasks/{taskId}/result")
    @PreAuthorize("hasRole('MENTEE')")
    public ResponseEntity<ProgramTaskResponse> updateResult(@PathVariable Long programId, @PathVariable Long taskId, @Valid @RequestBody UpdateProgramTaskResultRequest request) {
        return ResponseEntity.ok(taskService.updateResult(programId, taskId, request));
    }

    @PatchMapping("/tasks/{taskId}/submit")
    @PreAuthorize("hasRole('MENTEE')")
    public ResponseEntity<ProgramTaskResponse> submit(@PathVariable Long programId, @PathVariable Long taskId) {
        return ResponseEntity.ok(taskService.submit(programId, taskId));
    }

    @PostMapping("/tasks/{taskId}/review")
    @PreAuthorize("hasRole('MENTOR')")
    public ResponseEntity<ProgramTaskResponse> review(@PathVariable Long programId, @PathVariable Long taskId, @Valid @RequestBody ReviewProgramTaskRequest request) {
        return ResponseEntity.ok(taskService.review(programId, taskId, request));
    }

    /**
     * Изменяет параметры задачи наставником.
     */
    @PutMapping("/tasks/{taskId}")
    @PreAuthorize("hasRole('MENTOR')")
    public ResponseEntity<ProgramTaskResponse> update(@PathVariable Long programId, @PathVariable Long taskId, @Valid @RequestBody UpdateProgramTaskRequest request) {
        return ResponseEntity.ok(taskService.update(programId, taskId, request));
    }
}

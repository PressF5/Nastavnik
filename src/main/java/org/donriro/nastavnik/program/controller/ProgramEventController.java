package org.donriro.nastavnik.program.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.program.dto.request.AddProgramEventRequest;
import org.donriro.nastavnik.program.dto.request.UpdateProgramEventRequest;
import org.donriro.nastavnik.program.dto.response.ProgramEventResponse;
import org.donriro.nastavnik.program.dto.response.ProgramTaskEventResponse;
import org.donriro.nastavnik.program.service.ProgramEventService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/mentorship-programs/{programId}")
@PreAuthorize("hasAnyRole('MENTOR', 'MENTEE')")
public class ProgramEventController {

    private final ProgramEventService programEventService;

    /**
     * Возвращает мероприятия, доступные для добавления в ППН.
     */
    @GetMapping("/events/available")
    public ResponseEntity<List<ProgramEventResponse.EventDetailsResponse>> getAvailable(@PathVariable Long programId) {
        return ResponseEntity.ok(programEventService.getAvailable(programId));
    }

    /**
     * Возвращает мероприятия, уже добавленные в ППН.
     */
    @GetMapping("/events")
    public ResponseEntity<List<ProgramEventResponse>> getAll(@PathVariable Long programId) {
        return ResponseEntity.ok(programEventService.getAll(programId));
    }

    /**
     * Добавляет мероприятие в ППН.
     */
    @PostMapping("/events")
    @PreAuthorize("hasRole('MENTOR')")
    public ResponseEntity<ProgramEventResponse> add(@PathVariable Long programId, @Valid @RequestBody AddProgramEventRequest request) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(programEventService.add(programId, request));
    }

    /**
     * Обновляет результат участия и примечания.
     */
    @PutMapping("/events/{programEventId}")
    @PreAuthorize("hasRole('MENTOR')")
    public ResponseEntity<ProgramEventResponse> update(@PathVariable Long programId, @PathVariable Long programEventId, @Valid @RequestBody UpdateProgramEventRequest request) {
        return ResponseEntity.ok(programEventService.update(programId, programEventId, request));
    }

    /**
     * Удаляет мероприятие из ППН.
     */
    @DeleteMapping("/events/{programEventId}")
    @PreAuthorize("hasRole('MENTOR')")
    public ResponseEntity<Void> delete(@PathVariable Long programId, @PathVariable Long programEventId) {
        programEventService.delete(programId, programEventId);
        return ResponseEntity.noContent().build();
    }

    /**
     * Привязывает мероприятие из ППН к задаче.
     */
    @PostMapping("/tasks/{taskId}/events/{programEventId}")
    @PreAuthorize("hasRole('MENTOR')")
    public ResponseEntity<ProgramTaskEventResponse> addToTask(@PathVariable Long programId, @PathVariable Long taskId, @PathVariable Long programEventId) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(programEventService.addToTask(programId, taskId, programEventId));
    }

    /**
     * Удаляет связь мероприятия с задачей.
     */
    @DeleteMapping("/tasks/{taskId}/events/{programEventId}")
    @PreAuthorize("hasRole('MENTOR')")
    public ResponseEntity<Void> removeFromTask(@PathVariable Long programId, @PathVariable Long taskId, @PathVariable Long programEventId) {
        programEventService.removeFromTask(programId, taskId, programEventId);
        return ResponseEntity.noContent().build();
    }
}
package org.donriro.nastavnik.program.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.program.dto.request.SaveProgramTaskMaterialRequest;
import org.donriro.nastavnik.program.dto.response.ProgramTaskMaterialResponse;
import org.donriro.nastavnik.program.service.ProgramTaskMaterialService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/mentorship-programs/{programId}/tasks/{taskId}/materials")
@PreAuthorize("hasAnyRole('MENTOR', 'MENTEE')")
public class ProgramTaskMaterialController {

    private final ProgramTaskMaterialService materialService;

    @GetMapping
    public ResponseEntity<List<ProgramTaskMaterialResponse>> getAll(@PathVariable Long programId, @PathVariable Long taskId) {
        return ResponseEntity.ok(materialService.getAll(programId, taskId));
    }

    @PostMapping
    public ResponseEntity<ProgramTaskMaterialResponse> create(@PathVariable Long programId, @PathVariable Long taskId, @Valid @RequestBody SaveProgramTaskMaterialRequest request) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(materialService.create(programId, taskId, request));
    }

    @PutMapping("/{materialId}")
    public ResponseEntity<ProgramTaskMaterialResponse> update(@PathVariable Long programId, @PathVariable Long taskId, @PathVariable Long materialId, @Valid @RequestBody SaveProgramTaskMaterialRequest request) {
        return ResponseEntity.ok(materialService.update(programId, taskId, materialId, request));
    }

    @DeleteMapping("/{materialId}")
    public ResponseEntity<Void> delete(@PathVariable Long programId, @PathVariable Long taskId, @PathVariable Long materialId) {
        materialService.delete(programId, taskId, materialId);
        return ResponseEntity.noContent().build();
    }
}

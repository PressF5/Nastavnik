package org.donriro.nastavnik.program.controller;

import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.program.dto.response.ProgramDocumentGenerationResponse;
import org.donriro.nastavnik.program.service.ProgramDocumentGenerationService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/mentorship-programs/{programId}/documents")
public class ProgramDocumentController {

    private final ProgramDocumentGenerationService documentService;

    /**
     * Возвращает историю генерации PDF по ППН.
     */
    @GetMapping("/history")
    @PreAuthorize("hasAnyRole('MENTOR', 'MENTEE')")
    public ResponseEntity<List<ProgramDocumentGenerationResponse>> getHistory(@PathVariable Long programId) {
        return ResponseEntity.ok(documentService.getHistory(programId));
    }
}
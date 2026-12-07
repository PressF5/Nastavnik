package org.donriro.nastavnik.program.controller;

import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.program.dto.response.ProgramDocumentGenerationResponse;
import org.donriro.nastavnik.program.service.ProgramDocumentGenerationService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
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

    /**
     * Формирует и возвращает PDF завершённой ППН.
     */
    @GetMapping("/pdf")
    @PreAuthorize("hasAnyRole('MENTOR', 'MENTEE')")
    public ResponseEntity<byte[]> generatePdf(@PathVariable Long programId) {
        byte[] pdf = documentService.generatePdf(programId);

        HttpHeaders headers = new HttpHeaders();

        headers.setContentType(MediaType.APPLICATION_PDF);

        headers.setContentDisposition(ContentDisposition.attachment()
                        .filename("mentorship-program-" + programId + ".pdf", StandardCharsets.UTF_8)
                        .build());

        headers.setContentLength(pdf.length);

        return ResponseEntity.ok().headers(headers).body(pdf);
    }
}
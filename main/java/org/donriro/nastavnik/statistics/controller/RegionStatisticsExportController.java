package org.donriro.nastavnik.statistics.controller;

import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.security.principal.CustomUserDetails;
import org.donriro.nastavnik.statistics.service.RegionStatisticsExportService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/admin/statistics")
@RequiredArgsConstructor
@PreAuthorize("hasRole('REGION_ADMIN')")
public class RegionStatisticsExportController {

    private static final MediaType XLSX_MEDIA_TYPE = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    );

    private final RegionStatisticsExportService exportService;

    @GetMapping("/mentors.xlsx")
    public ResponseEntity<byte[]> exportMentors(@AuthenticationPrincipal CustomUserDetails principal) {
        return createResponse(exportService.exportMentors(principal.getUser().getId()), "dannye-o-nastavnikakh.xlsx");
    }

    @GetMapping("/mentees.xlsx")
    public ResponseEntity<byte[]> exportMentees(@AuthenticationPrincipal CustomUserDetails principal) {
        return createResponse(exportService.exportMentees(principal.getUser().getId()), "dannye-o-nastavlyaemykh.xlsx");
    }

    @GetMapping("/oo-administrators.xlsx")
    public ResponseEntity<byte[]> exportOoAdministrators(@AuthenticationPrincipal CustomUserDetails principal) {
        return createResponse(exportService.exportOoAdministrators(principal.getUser().getId()), "administratory-oo.xlsx");
    }

    @GetMapping("/msu-administrators.xlsx")
    public ResponseEntity<byte[]> exportMsuAdministrators(@AuthenticationPrincipal CustomUserDetails principal) {
        return createResponse(exportService.exportMsuAdministrators(principal.getUser().getId()), "administratory-msu.xlsx");
    }

    private ResponseEntity<byte[]> createResponse(byte[] content, String filename) {
        return ResponseEntity.ok()
                .contentType(XLSX_MEDIA_TYPE)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(filename, StandardCharsets.UTF_8)
                                .build()
                                .toString())
                .body(content);
    }
}

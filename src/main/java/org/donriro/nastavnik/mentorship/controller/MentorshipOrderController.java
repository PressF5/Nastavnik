package org.donriro.nastavnik.mentorship.controller;

import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.mentorship.service.MentorshipOrderService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/admin/mentorship-assignments/order")
public class MentorshipOrderController {

    private final MentorshipOrderService mentorshipOrderService;

    @GetMapping("/pdf")
    @PreAuthorize("hasRole('OO_ADMIN')")
    public ResponseEntity<byte[]> generateOrder(@RequestParam(required = false) Long academicYearId) {
        byte[] pdf = mentorshipOrderService.generateOrder(academicYearId);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename("prikaz-nastavnicheskie-pary.pdf", StandardCharsets.UTF_8)
                .build());
        headers.setContentLength(pdf.length);
        return ResponseEntity.ok().headers(headers).body(pdf);
    }
}
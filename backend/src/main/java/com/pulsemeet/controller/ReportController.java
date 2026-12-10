package com.pulsemeet.controller;

import com.pulsemeet.dto.auth.MessageResponse;
import com.pulsemeet.dto.user.CreateReportRequest;
import com.pulsemeet.security.UserPrincipal;
import com.pulsemeet.service.ReportService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @PostMapping
    public ResponseEntity<MessageResponse> createReport(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CreateReportRequest request
    ) {
        reportService.createReport(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new MessageResponse("Report submitted for review"));
    }
}

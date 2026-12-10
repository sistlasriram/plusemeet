package com.pulsemeet.service;

import com.pulsemeet.dto.user.CreateReportRequest;
import com.pulsemeet.exception.BadRequestException;
import com.pulsemeet.model.Report;
import com.pulsemeet.repository.ReportRepository;
import com.pulsemeet.security.InputSanitizer;
import org.springframework.stereotype.Service;

@Service
public class ReportService {

    private final ReportRepository reportRepository;
    private final UserService userService;
    private final InputSanitizer inputSanitizer;

    public ReportService(
            ReportRepository reportRepository,
            UserService userService,
            InputSanitizer inputSanitizer
    ) {
        this.reportRepository = reportRepository;
        this.userService = userService;
        this.inputSanitizer = inputSanitizer;
    }

    public Report createReport(String reporterId, CreateReportRequest request) {
        if (reporterId.equals(request.targetUserId())) {
            throw new BadRequestException("SELF_REPORT_NOT_ALLOWED", "Cannot report yourself");
        }
        userService.getUserEntityById(request.targetUserId());
        String cleanReason = inputSanitizer.sanitizePlainText(request.reason());
        if (cleanReason == null || cleanReason.length() < 5) {
            throw new BadRequestException("INVALID_REASON", "Report reason must be at least 5 characters");
        }

        Report report = new Report();
        report.setReporterId(reporterId);
        report.setTargetUserId(request.targetUserId());
        report.setChatId(request.chatId());
        report.setMessageId(request.messageId());
        report.setReason(cleanReason);
        return reportRepository.save(report);
    }
}

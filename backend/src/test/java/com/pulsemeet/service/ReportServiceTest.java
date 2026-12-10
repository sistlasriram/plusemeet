package com.pulsemeet.service;

import com.pulsemeet.dto.user.CreateReportRequest;
import com.pulsemeet.exception.BadRequestException;
import com.pulsemeet.model.Report;
import com.pulsemeet.model.User;
import com.pulsemeet.repository.ReportRepository;
import com.pulsemeet.security.InputSanitizer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

    @Mock private ReportRepository reportRepository;
    @Mock private UserService userService;

    private ReportService reportService;

    @BeforeEach
    void setUp() {
        reportService = new ReportService(reportRepository, userService, new InputSanitizer());
    }

    @Test
    void createReport_rejectsSelfReportAndSavesSanitizedReport() {
        assertThatThrownBy(() -> reportService.createReport("u1", new CreateReportRequest("u1", null, null, "Spamming")))
                .isInstanceOf(BadRequestException.class);

        when(userService.getUserEntityById("u2")).thenReturn(new User());
        when(reportRepository.save(any(Report.class))).thenAnswer(inv -> inv.getArgument(0));

        Report saved = reportService.createReport("u1", new CreateReportRequest(
                "u2", "chat-1", "msg-1", "<b>Spam</b> behavior"));

        assertThat(saved.getReporterId()).isEqualTo("u1");
        assertThat(saved.getTargetUserId()).isEqualTo("u2");
        assertThat(saved.getReason()).isEqualTo("Spam behavior");
    }
}

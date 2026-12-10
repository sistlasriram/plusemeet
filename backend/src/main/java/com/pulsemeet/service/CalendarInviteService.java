package com.pulsemeet.service;

import com.pulsemeet.model.Meeting;
import com.pulsemeet.model.User;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
public class CalendarInviteService {

    private static final Logger log = LoggerFactory.getLogger(CalendarInviteService.class);
    private static final DateTimeFormatter ICS_FORMATTER =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);

    private final JavaMailSender mailSender;
    private final String fromAddress;
    private final String frontendUrl;

    public CalendarInviteService(
            JavaMailSender mailSender,
            @Value("${app.mail.from:noreply@pulsemeet.local}") String fromAddress,
            @Value("${app.frontend-url:http://localhost:5173}") String frontendUrl
    ) {
        this.mailSender = mailSender;
        this.fromAddress = fromAddress;
        this.frontendUrl = frontendUrl;
    }

    public String buildIcsContent(Meeting meeting, User host) {
        Instant start = meeting.getScheduledAt() != null ? meeting.getScheduledAt() : Instant.now();
        Instant end = start.plusSeconds(3600);
        String joinUrl = frontendUrl + "/meet/" + meeting.getCode();
        String hostEmail = host != null ? host.getEmail() : fromAddress;
        String hostName = host != null ? host.getName() : "PulseMeet Host";

        return """
                BEGIN:VCALENDAR
                VERSION:2.0
                PRODID:-//PulseMeet//Video Meetings//EN
                METHOD:REQUEST
                BEGIN:VEVENT
                UID:%s@pulsemeet.local
                DTSTAMP:%s
                DTSTART:%s
                DTEND:%s
                SUMMARY:%s
                DESCRIPTION:Join PulseMeet video meeting: %s
                URL:%s
                ORGANIZER;CN=%s:mailto:%s
                STATUS:CONFIRMED
                END:VEVENT
                END:VCALENDAR
                """.formatted(
                meeting.getCode(),
                ICS_FORMATTER.format(Instant.now()),
                ICS_FORMATTER.format(start),
                ICS_FORMATTER.format(end),
                escapeIcsText(meeting.getTitle()),
                joinUrl,
                joinUrl,
                escapeIcsText(hostName),
                hostEmail
        );
    }

    public void sendMeetingInvite(Meeting meeting, User host, List<String> recipients, boolean isReminder) {
        if (recipients == null || recipients.isEmpty()) {
            return;
        }
        String ics = buildIcsContent(meeting, host);
        String joinUrl = frontendUrl + "/meet/" + meeting.getCode();
        String subject = (isReminder ? "Reminder (10m): " : "Meeting Invite: ") + meeting.getTitle();
        String body = """
                You are invited to a PulseMeet video meeting.

                Title: %s
                Meeting Code: %s
                Join Link: %s
                Scheduled Time (UTC): %s
                """.formatted(
                meeting.getTitle(),
                meeting.getCode(),
                joinUrl,
                meeting.getScheduledAt() != null ? meeting.getScheduledAt().toString() : "Instant"
        );

        for (String email : recipients) {
            try {
                MimeMessage mime = mailSender.createMimeMessage();
                MimeMessageHelper helper = new MimeMessageHelper(mime, true, StandardCharsets.UTF_8.name());
                helper.setFrom(fromAddress);
                helper.setTo(email);
                helper.setSubject(subject);
                helper.setText(body);
                helper.addAttachment("invite-" + meeting.getCode() + ".ics",
                        new ByteArrayResource(ics.getBytes(StandardCharsets.UTF_8)), "text/calendar");
                mailSender.send(mime);
            } catch (Exception ex) {
                log.warn("Failed to dispatch meeting calendar email: {}", ex.getMessage());
            }
        }
    }

    private String escapeIcsText(String input) {
        if (input == null) return "";
        return input.replace("\\", "\\\\")
                .replace(",", "\\,")
                .replace(";", "\\;")
                .replace("\n", "\\n");
    }
}

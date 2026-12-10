package com.pulsemeet.service;

import com.pulsemeet.model.Meeting;
import com.pulsemeet.model.MeetingStatus;
import com.pulsemeet.model.User;
import com.pulsemeet.repository.MeetingRepository;
import com.pulsemeet.repository.UserRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
public class MeetingReminderScheduler {

    private final MeetingRepository meetingRepository;
    private final UserRepository userRepository;
    private final CalendarInviteService calendarInviteService;

    public MeetingReminderScheduler(
            MeetingRepository meetingRepository,
            UserRepository userRepository,
            CalendarInviteService calendarInviteService
    ) {
        this.meetingRepository = meetingRepository;
        this.userRepository = userRepository;
        this.calendarInviteService = calendarInviteService;
    }

    @Scheduled(fixedDelay = 60000)
    public void sendUpcomingMeetingReminders() {
        Instant now = Instant.now();
        Instant windowEnd = now.plus(10, ChronoUnit.MINUTES);

        List<Meeting> upcoming = meetingRepository
                .findByStatusAndReminderSentFalseAndScheduledAtBetween(MeetingStatus.SCHEDULED, now, windowEnd);

        for (Meeting meeting : upcoming) {
            User host = userRepository.findById(meeting.getHostId()).orElse(null);
            Set<String> recipients = new LinkedHashSet<>();
            if (host != null && host.getEmail() != null) {
                recipients.add(host.getEmail());
            }
            if (meeting.getInvitedEmails() != null) {
                recipients.addAll(meeting.getInvitedEmails());
            }
            calendarInviteService.sendMeetingInvite(meeting, host, new ArrayList<>(recipients), true);
            meeting.setReminderSent(true);
            meetingRepository.save(meeting);
        }
    }
}

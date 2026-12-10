package com.pulsemeet.service;

import com.pulsemeet.model.Meeting;
import com.pulsemeet.model.MeetingStatus;
import com.pulsemeet.model.User;
import com.pulsemeet.repository.MeetingRepository;
import com.pulsemeet.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MeetingReminderSchedulerTest {

    @Mock private MeetingRepository meetingRepository;
    @Mock private UserRepository userRepository;
    @Mock private CalendarInviteService calendarInviteService;

    @Test
    void sendUpcomingMeetingReminders_sendsWithin10MinutesAndMarksFlag() {
        Meeting m = new Meeting();
        m.setId("m1");
        m.setCode("abc-defg-hij");
        m.setTitle("Daily Standup");
        m.setHostId("u1");
        m.setStatus(MeetingStatus.SCHEDULED);
        m.setScheduledAt(Instant.now().plus(5, ChronoUnit.MINUTES));
        m.setInvitedEmails(List.of("bob@example.com"));

        User host = new User();
        host.setId("u1");
        host.setEmail("alice@example.com");

        when(meetingRepository.findByStatusAndReminderSentFalseAndScheduledAtBetween(
                eq(MeetingStatus.SCHEDULED), any(), any())).thenReturn(List.of(m));
        when(userRepository.findById("u1")).thenReturn(Optional.of(host));

        MeetingReminderScheduler scheduler = new MeetingReminderScheduler(
                meetingRepository, userRepository, calendarInviteService);
        scheduler.sendUpcomingMeetingReminders();

        assertThat(m.isReminderSent()).isTrue();
        verify(calendarInviteService).sendMeetingInvite(
                eq(m), eq(host), eq(List.of("alice@example.com", "bob@example.com")), eq(true));
        verify(meetingRepository).save(m);
    }
}

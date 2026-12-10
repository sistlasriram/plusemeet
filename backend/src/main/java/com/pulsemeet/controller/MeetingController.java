package com.pulsemeet.controller;

import com.pulsemeet.dto.rtc.*;
import com.pulsemeet.security.UserPrincipal;
import com.pulsemeet.service.MeetingService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/meetings")
public class MeetingController {

    private final MeetingService meetingService;

    public MeetingController(MeetingService meetingService) {
        this.meetingService = meetingService;
    }

    @PostMapping
    public ResponseEntity<MeetingDto> createMeeting(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CreateMeetingRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(meetingService.createMeeting(principal.getId(), request));
    }

    @GetMapping
    public ResponseEntity<List<MeetingDto>> listMeetings(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(meetingService.listUserMeetings(principal.getId()));
    }

    @GetMapping("/{code}")
    public ResponseEntity<MeetingDto> getMeeting(@PathVariable String code) {
        return ResponseEntity.ok(meetingService.getMeetingByCode(code));
    }

    @PostMapping("/{code}/join")
    public ResponseEntity<MeetingJoinResponse> joinMeeting(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String code
    ) {
        return ResponseEntity.ok(meetingService.joinMeeting(code, principal.getId()));
    }

    @PostMapping("/{code}/leave")
    public ResponseEntity<MeetingDto> leaveMeeting(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String code
    ) {
        return ResponseEntity.ok(meetingService.leaveMeeting(code, principal.getId()));
    }

    @PostMapping("/{code}/admit/{userId}")
    public ResponseEntity<MeetingDto> admitParticipant(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String code,
            @PathVariable String userId
    ) {
        return ResponseEntity.ok(meetingService.admitParticipant(code, principal.getId(), userId));
    }

    @PostMapping("/{code}/reject/{userId}")
    public ResponseEntity<MeetingDto> rejectParticipant(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String code,
            @PathVariable String userId
    ) {
        return ResponseEntity.ok(meetingService.rejectParticipant(code, principal.getId(), userId));
    }

    @PostMapping("/{code}/remove/{userId}")
    public ResponseEntity<MeetingDto> removeParticipant(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String code,
            @PathVariable String userId
    ) {
        return ResponseEntity.ok(meetingService.removeParticipant(code, principal.getId(), userId));
    }

    @PostMapping("/{code}/mute-all")
    public ResponseEntity<MeetingDto> muteAll(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String code
    ) {
        return ResponseEntity.ok(meetingService.muteAll(code, principal.getId()));
    }

    @PostMapping("/{code}/lock")
    public ResponseEntity<MeetingDto> setLocked(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String code,
            @RequestBody MeetingToggleRequest request
    ) {
        return ResponseEntity.ok(meetingService.setLocked(code, principal.getId(), request.enabled()));
    }

    @PostMapping("/{code}/waiting-room")
    public ResponseEntity<MeetingDto> setWaitingRoom(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String code,
            @RequestBody MeetingToggleRequest request
    ) {
        return ResponseEntity.ok(meetingService.setWaitingRoom(code, principal.getId(), request.enabled()));
    }

    @PostMapping("/{code}/transfer-host/{newHostId}")
    public ResponseEntity<MeetingDto> transferHost(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String code,
            @PathVariable String newHostId
    ) {
        return ResponseEntity.ok(meetingService.transferHost(code, principal.getId(), newHostId));
    }

    @PostMapping("/{code}/end")
    public ResponseEntity<MeetingDto> endMeeting(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String code
    ) {
        return ResponseEntity.ok(meetingService.endMeeting(code, principal.getId()));
    }

    @PostMapping("/{code}/recording")
    public ResponseEntity<MeetingDto> attachRecording(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String code,
            @Valid @RequestBody MeetingRecordingRequest request
    ) {
        return ResponseEntity.ok(meetingService.attachRecording(code, principal.getId(), request.recordingUrl()));
    }

    @GetMapping(value = "/{code}/ics", produces = "text/calendar")
    public ResponseEntity<String> downloadIcs(@PathVariable String code) {
        String ics = meetingService.buildIcsForMeeting(code);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"meeting-" + code + ".ics\"")
                .contentType(MediaType.parseMediaType("text/calendar; charset=utf-8"))
                .body(ics);
    }
}

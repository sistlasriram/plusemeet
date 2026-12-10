package com.pulsemeet.controller;

import com.pulsemeet.dto.rtc.CallRecordDto;
import com.pulsemeet.dto.rtc.IceServerDto;
import com.pulsemeet.security.UserPrincipal;
import com.pulsemeet.service.CallService;
import com.pulsemeet.service.IceServerService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/calls")
public class CallController {

    private final IceServerService iceServerService;
    private final CallService callService;

    public CallController(IceServerService iceServerService, CallService callService) {
        this.iceServerService = iceServerService;
        this.callService = callService;
    }

    @GetMapping("/ice-servers")
    public ResponseEntity<List<IceServerDto>> getIceServers(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(iceServerService.getIceServersForUser(principal.getId()));
    }

    @GetMapping("/history")
    public ResponseEntity<List<CallRecordDto>> getHistory(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(value = "limit", defaultValue = "30") int limit
    ) {
        return ResponseEntity.ok(callService.getCallHistory(principal.getId(), limit));
    }
}

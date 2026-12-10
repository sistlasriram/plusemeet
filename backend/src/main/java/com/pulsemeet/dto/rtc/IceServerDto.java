package com.pulsemeet.dto.rtc;

import java.util.List;

public record IceServerDto(
        List<String> urls,
        String username,
        String credential
) {}

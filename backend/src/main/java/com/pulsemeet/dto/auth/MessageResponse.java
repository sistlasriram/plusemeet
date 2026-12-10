package com.pulsemeet.dto.auth;

import com.fasterxml.jackson.annotation.JsonInclude;

public record MessageResponse(
        String message,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        String devOtp
) {
    public MessageResponse(String message) {
        this(message, null);
    }
}

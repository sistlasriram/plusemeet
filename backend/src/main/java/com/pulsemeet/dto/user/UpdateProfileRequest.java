package com.pulsemeet.dto.user;

import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
        @Size(min = 2, max = 80, message = "Name must be between 2 and 80 characters")
        String name,

        @Size(max = 240, message = "About must be at most 240 characters")
        String about,

        @Size(max = 500, message = "Avatar URL must be at most 500 characters")
        String avatarUrl
) {}

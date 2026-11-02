package com.careLink.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record DeviceRegistrationRequest(
        @NotBlank @Size(max = 512) String token,
        @NotBlank @Pattern(regexp = "ANDROID|IOS", message = "Platform must be ANDROID or IOS.") String platform) {}

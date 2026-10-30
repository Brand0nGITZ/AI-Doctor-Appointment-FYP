package com.careLink.backend.dto;

import jakarta.validation.constraints.NotBlank;

public record AttendanceCheckInRequest(@NotBlank String payload) {}

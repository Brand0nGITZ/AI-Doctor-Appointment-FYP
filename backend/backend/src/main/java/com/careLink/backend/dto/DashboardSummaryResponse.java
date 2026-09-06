package com.careLink.backend.dto;

import java.util.UUID;

public record DashboardSummaryResponse(UUID clinicId, String clinicName, String message) {}

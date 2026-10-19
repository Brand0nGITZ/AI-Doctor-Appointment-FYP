package com.careLink.backend.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * When triageSessionId is present, the visit reason is taken from that completed triage result
 * on the server and any client-supplied visitReason is ignored.
 */
public record PatientBookingRequest(@NotNull UUID slotId,
                                    @Size(max = 500) String visitReason,
                                    Long triageSessionId) {}

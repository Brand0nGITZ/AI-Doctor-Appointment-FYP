package com.careLink.backend.controller;

import com.careLink.backend.dto.AttendanceCheckInRequest;
import com.careLink.backend.dto.AttendanceCheckInResponse;
import com.careLink.backend.security.ClinicPrincipal;
import com.careLink.backend.service.AttendanceQrService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/attendance")
public class AttendanceController {
    private final AttendanceQrService attendance;
    public AttendanceController(AttendanceQrService attendance) { this.attendance = attendance; }

    @PostMapping("/check-in")
    AttendanceCheckInResponse checkIn(@AuthenticationPrincipal ClinicPrincipal principal,
                                      @Valid @RequestBody AttendanceCheckInRequest request) {
        return attendance.checkIn(principal, request.payload());
    }
}

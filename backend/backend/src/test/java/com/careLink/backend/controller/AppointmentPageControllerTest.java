package com.careLink.backend.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.careLink.backend.dto.AppointmentPageResponse;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.service.AttendanceQrService;
import java.time.LocalDate;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class AppointmentPageControllerTest {
    AttendanceQrService attendance = mock(AttendanceQrService.class);
    AppointmentPageController controller = new AppointmentPageController(attendance);

    @Test
    void showsTheDetailsAndTreatsNamesAsPlainText() {
        when(attendance.page("token")).thenReturn(new AppointmentPageResponse("<script>alert(1)</script>", "Clinic & Co",
                "Dr. Lee", LocalDate.of(2026, 11, 16), LocalTime.NOON, LocalTime.of(12, 20), "Confirmed"));

        var response = controller.appointment("token");

        assertEquals(200, response.getStatusCode().value());
        assertTrue(response.getBody().contains("&lt;script&gt;alert(1)&lt;/script&gt;"));
        assertFalse(response.getBody().contains("<script>"));
        assertTrue(response.getBody().contains("Clinic &amp; Co"));
        assertTrue(response.getBody().contains("Mon, 16 Nov 2026, 12:00 PM &ndash; 12:20 PM"));
        assertFalse(response.getBody().contains("Reference"), "The check-in code is for the patient and the clinic only.");
    }

    @Test
    void anInvalidLinkGetsAReadablePageInsteadOfAnError() {
        when(attendance.page("bad")).thenThrow(new ApiException(HttpStatus.BAD_REQUEST, "Invalid attendance QR code."));

        var response = controller.appointment("bad");

        assertEquals(404, response.getStatusCode().value());
        assertTrue(response.getBody().contains("This appointment link is not valid."));
    }

    @Test
    void aLinkForAnEarlierDaySaysTheAppointmentHasPassed() {
        when(attendance.page("old")).thenThrow(new ApiException(HttpStatus.GONE, "This appointment has passed."));

        var response = controller.appointment("old");

        assertEquals(410, response.getStatusCode().value());
        assertTrue(response.getBody().contains("This appointment has passed."));
    }
}

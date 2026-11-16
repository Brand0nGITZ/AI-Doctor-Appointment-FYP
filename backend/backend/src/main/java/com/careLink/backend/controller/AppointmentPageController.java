package com.careLink.backend.controller;

import com.careLink.backend.dto.AppointmentPageResponse;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.service.AttendanceQrService;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.HtmlUtils;

/** The page a phone opens when it scans a patient's check-in QR. It is public; the signed link is the only key. */
@RestController
public class AppointmentPageController {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);
    private static final String PAGE = """
            <!doctype html><html lang="en"><head><meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <title>CareLink appointment</title>
            <style>body{font-family:sans-serif;margin:0;padding:24px 16px;background:#e6efec;color:#12302d}
            main{max-width:420px;margin:0 auto;background:#fff;border-radius:16px;overflow:hidden}
            h1{margin:0;padding:18px 20px;background:#00756a;color:#fff;font-size:20px}
            dl{margin:0;padding:8px 20px 20px}dt{margin-top:14px;font-size:13px;color:#4b6562}
            dd{margin:2px 0 0;font-size:18px;font-weight:600}p{margin:0;padding:20px}</style></head>
            <body><main><h1>CareLink appointment</h1>%s</main></body></html>
            """;
    private final AttendanceQrService attendance;

    public AppointmentPageController(AttendanceQrService attendance) { this.attendance = attendance; }

    @GetMapping(value = "/appointment/{token}", produces = MediaType.TEXT_HTML_VALUE)
    ResponseEntity<String> appointment(@PathVariable String token) {
        try {
            AppointmentPageResponse page = attendance.page(token);
            String details = "<dl>" + row("Patient", page.patientName()) + row("Clinic", page.clinicName())
                    + row("Doctor", page.doctorName())
                    + row("Appointment", page.date().format(DATE) + ", " + page.startTime().format(TIME)
                            + " – " + page.endTime().format(TIME))
                    + row("Reference", page.reference()) + row("Status", page.status()) + "</dl>";
            return ResponseEntity.ok(PAGE.formatted(details));
        } catch (ApiException refused) {
            boolean passed = refused.getStatus() == HttpStatus.GONE;
            return ResponseEntity.status(passed ? HttpStatus.GONE : HttpStatus.NOT_FOUND).body(PAGE.formatted(passed
                    ? "<p>This appointment has passed.</p>"
                    : "<p>This appointment link is not valid. Open the QR again in the CareLink app.</p>"));
        }
    }

    private static String row(String label, String value) {
        return "<dt>" + label + "</dt><dd>" + HtmlUtils.htmlEscape(value == null ? "–" : value) + "</dd>";
    }
}

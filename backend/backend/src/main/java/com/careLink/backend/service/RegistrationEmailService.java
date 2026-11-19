package com.careLink.backend.service;

import com.careLink.backend.entity.Clinic;
import com.careLink.backend.entity.VerificationStatus;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * Emails the clinic's sign-in address and its owner whenever the automatic check decides a registration. Without
 * mail settings it logs and skips, so
 * registration still works on a machine with no email account configured.
 */
@Service
public class RegistrationEmailService {
    private static final Logger log = LoggerFactory.getLogger(RegistrationEmailService.class);
    private final ObjectProvider<JavaMailSender> mailSender;
    private final String host;
    private final String from;
    private final String portalUrl;

    public RegistrationEmailService(ObjectProvider<JavaMailSender> mailSender,
                                    @Value("${spring.mail.host:}") String host,
                                    @Value("${carelink.mail.from:}") String from,
                                    @Value("${carelink.clinic-portal-url:http://localhost:5173}") String portalUrl) {
        this.mailSender = mailSender; this.host = host; this.from = from;
        this.portalUrl = portalUrl.replaceAll("/+$", "");
    }

    public record Email(List<String> to, String subject, String body) {}

    /** Sends the status email. Returns false when email is not configured or sending failed; never throws. */
    public boolean sendStatus(Clinic clinic) {
        Email email = statusEmail(clinic, portalUrl);
        if (email == null) return false;
        JavaMailSender sender = mailSender.getIfAvailable();
        if (host == null || host.isBlank() || sender == null) {
            log.info("Registration email for clinic {} not sent: MAIL_HOST is not configured.", clinic.getId());
            return false;
        }
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            if (from != null && !from.isBlank()) message.setFrom(from);
            message.setTo(email.to().toArray(String[]::new));
            message.setSubject(email.subject());
            message.setText(email.body());
            sender.send(message);
            return true;
        } catch (RuntimeException exception) {
            log.warn("Registration email for clinic {} could not be sent: {}", clinic.getId(), exception.getMessage());
            return false;
        }
    }

    /** The email for the clinic's current status, or null when the status needs no email. */
    static Email statusEmail(Clinic clinic, String portalUrl) {
        Set<String> to = new LinkedHashSet<>();
        if (clinic.getEmail() != null) to.add(clinic.getEmail().toLowerCase());
        if (clinic.getOwnerEmail() != null) to.add(clinic.getOwnerEmail().toLowerCase());
        if (to.isEmpty()) return null;
        String greeting = "Dear " + (clinic.getOwnerName() == null ? clinic.getName() + " team" : clinic.getOwnerName()) + ",\n\n";
        String signIn = "Sign in to the CareLink clinic portal to see the details: " + portalUrl + "/clinic/login\n\n";
        String footer = "Registration number: " + clinic.getRegistrationNumber() + "\n\nCareLink Clinic Registration\n"
                + "This is an automated message. Please do not reply to this email.";
        VerificationStatus status = clinic.getVerificationStatus();
        String reason = clinic.getRejectionReason() == null ? "" : clinic.getRejectionReason().trim();
        return switch (status) {
            case PENDING -> new Email(List.copyOf(to), "CareLink: registration received for " + clinic.getName(),
                    greeting + "We have received the registration for " + clinic.getName() + ". CareLink is checking the "
                            + "SSM certificate and practice licence you uploaded, and we will email you with the outcome.\n\n"
                            + signIn + footer);
            case ADDITIONAL_INFO -> new Email(List.copyOf(to), "CareLink: please re-upload documents for " + clinic.getName(),
                    greeting + "The registration for " + clinic.getName() + " cannot be checked yet because a document is "
                            + "missing, blurry or unclear:\n\n" + bullet(reason) + "\n\n"
                            + "Sign in to the CareLink clinic portal and upload the corrected documents from your application "
                            + "status page: " + portalUrl + "/clinic/login\n\n" + footer);
            case VERIFIED -> new Email(List.copyOf(to), "CareLink: " + clinic.getName() + " is registered",
                    greeting + "Your clinic registration has been approved. " + clinic.getName() + " can now sign in to the "
                            + "CareLink clinic portal to set up doctors, opening hours and appointment slots.\n\n" + signIn + footer);
            case REJECTED -> new Email(List.copyOf(to), "CareLink: registration not approved for " + clinic.getName(),
                    greeting + "We are unable to approve the registration for " + clinic.getName() + ".\n\nReason:\n"
                            + bullet(reason) + "\n\nThis application, its sign-in account and the uploaded documents have "
                            + "been removed from CareLink. To try again, register a new application with documents that are "
                            + "current and match each other. You can use the same email address: " + portalUrl
                            + "/clinic/register\n\n" + footer);
        };
    }

    private static String bullet(String text) {
        if (text.isBlank()) return "- No reason was given. Please contact CareLink.";
        return String.join("\n", text.lines().map(String::strip).filter(line -> !line.isEmpty())
                .map(line -> line.startsWith("-") ? line : "- " + line).toList());
    }
}

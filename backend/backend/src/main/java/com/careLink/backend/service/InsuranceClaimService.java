package com.careLink.backend.service;

import com.careLink.backend.dto.InvoiceResponse;
import com.careLink.backend.entity.Clinic;
import com.careLink.backend.entity.ClinicPatient;
import com.careLink.backend.entity.ClinicStaff;
import com.careLink.backend.entity.DoctorProfile;
import com.careLink.backend.entity.Invoice;
import com.careLink.backend.entity.Treatment;
import com.careLink.backend.entity.TreatmentMedicalReport;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.DoctorProfileRepository;
import com.careLink.backend.repository.InvoiceRepository;
import com.careLink.backend.security.ClinicPrincipal;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Builds the two documents a patient can download from a paid invoice (report section 1.4.2) once the treating
 * doctor has written the visit's medical report (IMP-24): the medical report on its own, and a claim statement that
 * includes it. CareLink has no link to any insurer, so the claim's insurer is made up and it says it is a sample.
 */
@Service
public class InsuranceClaimService {
    static final String INSURER = "Demo Mutual Insurance (fictional)";
    static final String SAMPLE_NOTICE =
            "Sample for academic demonstration only. Not a real insurance document. Not sent to any insurer.";

    private static final ZoneId CLINIC_ZONE = ZoneId.of("Asia/Kuala_Lumpur");
    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH).withZone(CLINIC_ZONE);
    private static final Color BRAND = new Color(0x0F, 0x76, 0x6E);
    private static final Color LINE = new Color(0xD1, 0xD5, 0xDB);
    private static final Font TITLE = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, BRAND);
    private static final Font NOTICE = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, new Color(0xB4, 0x53, 0x09));
    private static final Font HEADING = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, BRAND);
    private static final Font BODY = FontFactory.getFont(FontFactory.HELVETICA, 10);
    private static final Font BOLD = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10);

    public record PdfFile(String filename, byte[] content) {}

    private final InvoiceRepository invoices;
    private final DoctorProfileRepository doctorProfiles;

    public InsuranceClaimService(InvoiceRepository invoices, DoctorProfileRepository doctorProfiles) {
        this.invoices = invoices; this.doctorProfiles = doctorProfiles;
    }

    @Transactional(readOnly = true)
    public PdfFile claimFor(ClinicPrincipal principal, UUID invoiceId) {
        Invoice invoice = paidInvoiceWithReport(principal, invoiceId, "The insurance claim",
                " The claim unlocks once they do.");
        if (!invoice.isInsuranceClaimable())
            throw new ApiException(HttpStatus.CONFLICT, "Insurance claims are for bills of RM 100 or more.");
        return new PdfFile("insurance-claim-" + invoice.getInvoiceNumber() + ".pdf", renderClaim(invoice));
    }

    /** The doctor's report on its own, for patients who are not claiming insurance. */
    @Transactional(readOnly = true)
    public PdfFile medicalReportFor(ClinicPrincipal principal, UUID invoiceId) {
        Invoice invoice = paidInvoiceWithReport(principal, invoiceId, "The medical report", "");
        return new PdfFile("medical-report-" + invoice.getInvoiceNumber() + ".pdf", renderReport(invoice));
    }

    private Invoice paidInvoiceWithReport(ClinicPrincipal principal, UUID invoiceId, String document,
            String unlockNote) {
        Invoice invoice = invoices.findPatientInvoice(invoiceId, principal.uid())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Invoice was not found."));
        if (!invoice.isPaid())
            throw new ApiException(HttpStatus.CONFLICT, document + " unlocks once this invoice is paid.");
        if (invoice.getTreatment().getMedicalReport() == null)
            throw new ApiException(HttpStatus.CONFLICT,
                    "Your doctor hasn't written the medical report yet." + unlockNote);
        return invoice;
    }

    private byte[] renderReport(Invoice invoice) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document page = new Document(PageSize.A4, 48, 48, 44, 44);
        PdfWriter.getInstance(page, out);
        page.open();
        page.add(spaced(new Paragraph("Medical Report", TITLE), 0, 6));
        PdfPTable details = table(new float[] {1, 3});
        patientClinicAndVisit(details, invoice);
        medicalReport(details, invoice.getTreatment());
        page.add(details);
        page.add(spaced(new Paragraph("No doctor's signature or clinic stamp is included.", BODY), 12, 0));
        page.close();
        return out.toByteArray();
    }

    private byte[] renderClaim(Invoice invoice) {
        Treatment treatment = invoice.getTreatment();
        ClinicPatient patient = treatment.getAppointment().getPatient();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document page = new Document(PageSize.A4, 48, 48, 44, 44);
        PdfWriter.getInstance(page, out);
        page.open();
        page.add(new Paragraph("Insurance Claim Statement", TITLE));
        page.add(spaced(new Paragraph(SAMPLE_NOTICE, NOTICE), 4, 6));

        PdfPTable details = table(new float[] {1, 3});
        section(details, "Claim");
        row(details, "Claim reference", "CLM-" + invoice.getInvoiceNumber().substring(4));
        row(details, "Date issued", DATE.format(Instant.now()));
        row(details, "Claim status", "Not submitted (download only)");
        section(details, "Insurer");
        row(details, "Insurer", INSURER);
        row(details, "Policy number", "DEMO-" + patient.getReference());
        patientClinicAndVisit(details, invoice);
        textRow(details, "Diagnosis", treatment.getMedicalReport().getDiagnosis());
        medicalReport(details, treatment);
        page.add(details);

        PdfPTable charges = table(new float[] {5, 1, 2});
        section(charges, "Charges");
        chargeRow(charges, "Item", "Qty", "Amount", BOLD);
        for (InvoiceResponse.LineItem line : InvoiceResponse.from(invoice).lineItems())
            chargeRow(charges, line.description(), String.valueOf(line.quantity()), money(line.lineTotal()), BODY);
        chargeRow(charges, "Total paid", "", money(invoice.getTotalAmount()), BOLD);
        page.add(charges);

        PdfPTable payment = table(new float[] {1, 3});
        section(payment, "Payment");
        row(payment, "Invoice", invoice.getInvoiceNumber());
        row(payment, "Status", "PAID on " + DATE.format(invoice.getPaidAt()));
        row(payment, "Method", Invoice.STRIPE.equals(invoice.getPaymentMethod()) ? "Paid online" : "Paid at clinic counter");
        page.add(payment);

        page.add(spaced(new Paragraph("No doctor's signature or clinic stamp is included.", BODY), 12, 0));
        page.close();
        return out.toByteArray();
    }

    private void patientClinicAndVisit(PdfPTable details, Invoice invoice) {
        Treatment treatment = invoice.getTreatment();
        ClinicPatient patient = treatment.getAppointment().getPatient();
        Clinic clinic = invoice.getClinic();
        section(details, "Patient");
        row(details, "Name", patient.getFullName());
        row(details, "IC number", patient.getIcNumber());
        row(details, "Phone", patient.getPhone());
        section(details, "Clinic");
        row(details, "Name", clinic.getName());
        row(details, "Address", address(clinic));
        row(details, "Phone", clinic.getPhone());
        section(details, "Visit");
        row(details, "Doctor", treatment.getDoctorName());
        row(details, "Registration no.", registrationNumber(treatment));
        row(details, "Date of visit", DATE.format(treatment.getVisitDate()));
    }

    private static void medicalReport(PdfPTable details, Treatment treatment) {
        TreatmentMedicalReport report = treatment.getMedicalReport();
        section(details, "Medical report");
        textRow(details, "Symptoms", report.getSymptoms());
        textRow(details, "Diagnosis", report.getDiagnosis());
        textRow(details, "Reasons for treatment", report.getTreatmentReasons());
        row(details, "Written by", treatment.getDoctorName());
        row(details, "Date written", DATE.format(report.getUpdatedAt()));
    }

    private String registrationNumber(Treatment treatment) {
        ClinicStaff doctor = treatment.getDoctorStaff();
        if (doctor == null) return "Not recorded";
        return doctorProfiles.findByUserId(doctor.getUser().getId())
                .map(DoctorProfile::getRegistrationNumber).orElse("Not recorded");
    }

    /** Some clinics type the full address into the address field, so parts already in it are not repeated. */
    static String address(Clinic clinic) {
        String street = clinic.getAddress();
        return Stream.concat(Stream.of(street), Stream.of(clinic.getPostcode(), clinic.getCity(), clinic.getState())
                        .filter(Objects::nonNull).filter(part -> !street.contains(part)))
                .collect(Collectors.joining(", "));
    }

    private static String money(BigDecimal amount) { return "RM " + amount.setScale(2); }

    private static Paragraph spaced(Paragraph paragraph, float before, float after) {
        paragraph.setSpacingBefore(before);
        paragraph.setSpacingAfter(after);
        return paragraph;
    }

    private static PdfPTable table(float[] widths) {
        PdfPTable table = new PdfPTable(widths);
        table.setWidthPercentage(100);
        return table;
    }

    private static void section(PdfPTable table, String title) {
        PdfPCell cell = cell(title, HEADING, Element.ALIGN_LEFT);
        cell.setColspan(table.getNumberOfColumns());
        cell.setBorder(Rectangle.BOTTOM);
        cell.setBorderColor(LINE);
        cell.setPaddingTop(8);
        table.addCell(cell);
    }

    private static void row(PdfPTable table, String label, String value) {
        table.addCell(cell(label, BODY, Element.ALIGN_LEFT));
        table.addCell(cell(value, BOLD, Element.ALIGN_LEFT));
    }

    /** The doctor's free text can run to several lines, so its lines get a little more space. */
    private static void textRow(PdfPTable table, String label, String value) {
        for (PdfPCell part : new PdfPCell[] {cell(label, BODY, Element.ALIGN_LEFT), cell(value, BOLD, Element.ALIGN_LEFT)}) {
            part.setLeading(0, 1.3f);
            table.addCell(part);
        }
    }

    private static void chargeRow(PdfPTable table, String item, String quantity, String amount, Font font) {
        table.addCell(cell(item, font, Element.ALIGN_LEFT));
        table.addCell(cell(quantity, font, Element.ALIGN_RIGHT));
        table.addCell(cell(amount, font, Element.ALIGN_RIGHT));
    }

    private static PdfPCell cell(String text, Font font, int alignment) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setHorizontalAlignment(alignment);
        cell.setPadding(2.5f);
        return cell;
    }
}

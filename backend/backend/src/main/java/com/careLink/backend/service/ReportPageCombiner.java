package com.careLink.backend.service;

import com.careLink.backend.exception.ApiException;
import com.lowagie.text.Document;
import com.lowagie.text.Image;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfWriter;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;

/**
 * Turns several photos of a report's pages into one PDF, in the order chosen, so a multi-page report is stored,
 * read by OCR and compared as a single report, exactly like an uploaded multi-page PDF.
 *
 * <p>The OCR service renders PDF pages at twice their size in points, so each page is sized at half the photo's
 * pixel size: OCR then sees every photo at its original sharpness.
 */
public final class ReportPageCombiner {
    public static final int MAX_PAGES = 10;
    static final long MAX_PAGE_BYTES = 10L * 1024 * 1024;
    static final long MAX_COMBINED_BYTES = 10L * 1024 * 1024;
    /** Longest side kept for each page; larger photos are scaled down to keep the PDF under the upload limit. */
    static final int MAX_SIDE_PIXELS = 2200;
    private static final float JPEG_QUALITY = 0.85f;

    private ReportPageCombiner() {}

    /** The uploaded files as one report: a single file is returned as it is, several photos become one PDF. */
    public static MultipartFile combine(List<MultipartFile> files) {
        List<MultipartFile> pages = files == null ? List.of() : files.stream().filter(file -> file != null && !file.isEmpty()).toList();
        if (pages.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "Select a medical report file.");
        if (pages.size() == 1) return pages.get(0);
        if (pages.size() > MAX_PAGES)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Upload up to " + MAX_PAGES + " pages at a time.");
        for (int index = 0; index < pages.size(); index++) {
            MultipartFile page = pages.get(index);
            String type = page.getContentType() == null ? "" : page.getContentType();
            if (type.equals(MediaType.APPLICATION_PDF_VALUE) || (page.getOriginalFilename() != null && page.getOriginalFilename().toLowerCase().endsWith(".pdf")))
                throw new ApiException(HttpStatus.BAD_REQUEST, "A PDF already holds all its pages. Upload the PDF on its own, or several photos of the pages.");
            if (page.getSize() > MAX_PAGE_BYTES)
                throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "Page " + (index + 1) + " is larger than 10 MB.");
        }
        byte[] pdf = toPdf(pages);
        if (pdf.length > MAX_COMBINED_BYTES)
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "These pages add up to more than 10 MB. Upload fewer pages at a time.");
        String first = pages.get(0).getOriginalFilename();
        String base = first == null || first.isBlank() ? "medical-report" : first.replaceAll("\\.[A-Za-z0-9]+$", "");
        return new InMemoryFile(pdf, base + " (" + pages.size() + " pages).pdf");
    }

    private static byte[] toPdf(List<MultipartFile> pages) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document();
        document.setMargins(0, 0, 0, 0);
        try {
            PdfWriter.getInstance(document, out);
            for (int index = 0; index < pages.size(); index++) {
                BufferedImage photo = read(pages.get(index), index + 1);
                byte[] jpeg = jpeg(photo);
                Rectangle size = new Rectangle(photo.getWidth() / 2f, photo.getHeight() / 2f);
                document.setPageSize(size);
                if (index == 0) document.open(); else document.newPage();
                Image image = Image.getInstance(jpeg);
                image.scaleAbsolute(size.getWidth(), size.getHeight());
                image.setAbsolutePosition(0, 0);
                document.add(image);
            }
        } catch (ApiException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The pages could not be combined into one report. Try clearer JPG or PNG photos.");
        } finally {
            if (document.isOpen()) document.close();
        }
        return out.toByteArray();
    }

    private static BufferedImage read(MultipartFile page, int number) throws IOException {
        BufferedImage image;
        try (InputStream input = page.getInputStream()) { image = ImageIO.read(input); }
        if (image == null)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Page " + number + " is not a JPG or PNG image.");
        double scale = Math.min(1.0, MAX_SIDE_PIXELS / (double) Math.max(image.getWidth(), image.getHeight()));
        int width = Math.max(1, (int) Math.round(image.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(image.getHeight() * scale));
        // Draw onto a white RGB canvas: JPEG has no transparency, and PNG screenshots often do.
        BufferedImage rgb = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = rgb.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        graphics.setColor(java.awt.Color.WHITE);
        graphics.fillRect(0, 0, width, height);
        graphics.drawImage(image, 0, 0, width, height, null);
        graphics.dispose();
        return rgb;
    }

    private static byte[] jpeg(BufferedImage image) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (MemoryCacheImageOutputStream output = new MemoryCacheImageOutputStream(bytes)) {
            writer.setOutput(output);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(JPEG_QUALITY);
            writer.write(null, new IIOImage(image, null, null), param);
        } finally { writer.dispose(); }
        return bytes.toByteArray();
    }

    /** The combined PDF, handed to the same storage and OCR steps as an uploaded file. */
    static final class InMemoryFile implements MultipartFile {
        private final byte[] content;
        private final String filename;

        InMemoryFile(byte[] content, String filename) { this.content = content; this.filename = filename; }

        @Override public String getName() { return "file"; }
        @Override public String getOriginalFilename() { return filename; }
        @Override public String getContentType() { return MediaType.APPLICATION_PDF_VALUE; }
        @Override public boolean isEmpty() { return content.length == 0; }
        @Override public long getSize() { return content.length; }
        @Override public byte[] getBytes() { return content.clone(); }
        @Override public InputStream getInputStream() { return new ByteArrayInputStream(content); }
        @Override public void transferTo(java.io.File destination) throws IOException { java.nio.file.Files.write(destination.toPath(), content); }
    }
}

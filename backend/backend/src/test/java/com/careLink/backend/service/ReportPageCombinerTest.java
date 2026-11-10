package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;

import com.careLink.backend.exception.ApiException;
import com.lowagie.text.pdf.PdfReader;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

class ReportPageCombinerTest {
    static MockMultipartFile photo(String name, int width, int height) throws Exception {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return new MockMultipartFile("files", name, "image/png", out.toByteArray());
    }

    @Test
    void combinesPhotosIntoOnePdfInTheChosenOrder() throws Exception {
        MultipartFile combined = ReportPageCombiner.combine(List.of(photo("page-1.png", 1200, 1700),
                photo("page-2.png", 1700, 1200), photo("page-3.png", 3000, 4000)));

        assertEquals("application/pdf", combined.getContentType());
        assertEquals("page-1 (3 pages).pdf", combined.getOriginalFilename());
        PdfReader reader = new PdfReader(combined.getBytes());
        assertEquals(3, reader.getNumberOfPages());
        // Pages are half the photo's pixels in points, so OCR's 2x rendering sees the original sharpness.
        assertEquals(600f, reader.getPageSize(1).getWidth(), 0.5f);
        assertEquals(850f, reader.getPageSize(2).getWidth(), 0.5f);
        // Very large photos are scaled down to 2200 px on the long side.
        assertEquals(1100f, reader.getPageSize(3).getHeight(), 0.5f);
        reader.close();
    }

    @Test
    void aSingleFileIsKeptAsItIs() throws Exception {
        MockMultipartFile single = photo("report.png", 800, 1000);
        assertSame(single, ReportPageCombiner.combine(List.of(single)));
    }

    @Test
    void refusesPdfsMixedWithPhotosAndTooManyPages() throws Exception {
        MockMultipartFile pdf = new MockMultipartFile("files", "report.pdf", "application/pdf", "%PDF-1.4".getBytes());
        var mixed = assertThrows(ApiException.class, () -> ReportPageCombiner.combine(List.of(pdf, photo("p.png", 10, 10))));
        assertTrue(mixed.getMessage().startsWith("A PDF already holds all its pages."));

        MockMultipartFile page = photo("p.png", 10, 10);
        var tooMany = assertThrows(ApiException.class, () -> ReportPageCombiner.combine(java.util.Collections.nCopies(11, page)));
        assertEquals("Upload up to 10 pages at a time.", tooMany.getMessage());
    }
}

package za.co.oip.documents;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import za.co.oip.forms.TesseractOcr;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Scanned pages of tender PDFs are read with OCR in the background job; Tesseract itself is stubbed here. */
class TextExtractorOcrTest {

    TesseractOcr ocr;

    @BeforeEach
    void stubOcr() {
        ocr = mock(TesseractOcr.class);
        when(ocr.isAvailable()).thenReturn(true);
        when(ocr.dpi()).thenReturn(36);
        when(ocr.readText(any(BufferedImage.class))).thenReturn("Contractors must have a CIDB grading of 6CE or higher.\n");
    }

    /** A PDF with a text page followed by {@code scanned} pages that have no text layer. */
    static byte[] pdf(int scanned) throws IOException {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                cs.newLineAtOffset(72, 700);
                cs.showText("Invitation to bid for conveyor belt splicing services");
                cs.endText();
            }
            for (int i = 0; i < scanned; i++) doc.addPage(new PDPage());
            doc.save(out);
            return out.toByteArray();
        }
    }

    @Test
    void readsScannedPagesAfterTheTextLayer() throws IOException {
        TextExtractor.Extraction e = new TextExtractor(ocr, 10).extractWithOcr(pdf(1), "tender.pdf");

        assertThat(e.contentType()).isEqualTo("application/pdf");
        assertThat(e.text()).contains("conveyor belt splicing")
                .contains("===== Page 2 (scanned, read by OCR) =====")
                .contains("CIDB grading of 6CE");
        verify(ocr, times(1)).readText(any());
    }

    @Test
    void stopsAtTheLimitAndSaysSo() throws IOException {
        TextExtractor.Extraction e = new TextExtractor(ocr, 1).extractWithOcr(pdf(3), "tender.pdf");

        verify(ocr, times(1)).readText(any());
        assertThat(e.text()).contains("[Scanned pages not read by OCR: 2 (the limit is 1 per document)]");
    }

    @Test
    void plainExtractionAndDigitalPdfsNeverRunOcr() throws IOException {
        assertThat(new TextExtractor(ocr, 10).extract(pdf(2), "tender.pdf").text()).doesNotContain("read by OCR");
        assertThat(new TextExtractor(ocr, 10).extractWithOcr(pdf(0), "tender.pdf").text()).doesNotContain("read by OCR");
        assertThat(new TextExtractor(ocr, 0).extractWithOcr(pdf(2), "tender.pdf").text()).doesNotContain("read by OCR");
        verify(ocr, never()).readText(any());
    }

    @Test
    void anOcrFailureKeepsTheTextLayer() throws IOException {
        when(ocr.readText(any(BufferedImage.class))).thenThrow(new IllegalStateException("OCR timed out"));

        TextExtractor.Extraction e = new TextExtractor(ocr, 10).extractWithOcr(pdf(1), "tender.pdf");
        assertThat(e.text()).contains("conveyor belt splicing").doesNotContain("read by OCR");
    }
}

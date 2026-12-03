package za.co.oip.documents;

import org.apache.tika.detect.DefaultDetector;
import org.apache.tika.io.TikaInputStream;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.mime.MediaType;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.sax.BodyContentHandler;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import za.co.oip.forms.OcrProperties;
import za.co.oip.forms.TesseractOcr;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Extracts plain text from documents with Apache Tika. Only an allow-list of formats is accepted; the content
 * type is detected from the bytes (not trusted from the server or file name). Macros and embedded executables
 * are never run: Tika only reads document structure, and embedded documents are not recursed into.
 * <p>
 * {@link #extractWithOcr} also reads scanned PDF pages (pages with almost no text layer) with Tesseract, up to
 * {@code oip.ocr.extraction-max-pages} per document. It is meant for the background document job: OCR costs a few
 * seconds of CPU per page, so requests that wait for the result use {@link #extract}.
 */
@Component
public class TextExtractor {

    public static final int MAX_CHARS = 2_000_000;

    static final Set<String> ALLOWED_TYPES = Set.of(
            "application/pdf",
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.ms-excel",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/x-tika-ooxml",
            "application/x-tika-msoffice",
            "application/vnd.ms-powerpoint",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "application/vnd.oasis.opendocument.text",
            "application/vnd.oasis.opendocument.spreadsheet",
            "application/vnd.oasis.opendocument.presentation",
            "text/plain",
            "text/csv");

    static final String ZIP = "application/zip";
    /** Limits for tender packs delivered as ZIP files (protect against zip bombs). */
    static final int ZIP_MAX_ENTRIES = 60;
    static final long ZIP_MAX_ENTRY_BYTES = 40L * 1024 * 1024;
    static final long ZIP_MAX_TOTAL_BYTES = 200L * 1024 * 1024;

    public record Extraction(String contentType, String text, boolean truncated, Integer pageCount) {
    }

    public static class UnsupportedDocumentException extends RuntimeException {
        public UnsupportedDocumentException(String message) {
            super(message);
        }
    }

    private static final Logger log = LoggerFactory.getLogger(TextExtractor.class);
    /** A PDF page with fewer non-space characters than this is treated as scanned (as in form filling). */
    static final int SCANNED_PAGE_CHARS = 20;

    private final AutoDetectParser parser = new AutoDetectParser();
    private final DefaultDetector detector = new DefaultDetector();
    private final TesseractOcr ocr;
    private final int ocrMaxPages;

    /** Without OCR. */
    public TextExtractor() {
        this(null, 0);
    }

    @Autowired
    public TextExtractor(TesseractOcr ocr, OcrProperties ocrProperties) {
        this(ocr, ocrProperties.extractionMaxPages());
    }

    TextExtractor(TesseractOcr ocr, int ocrMaxPages) {
        this.ocr = ocr;
        this.ocrMaxPages = ocrMaxPages;
    }

    public String detect(byte[] data, String fileName) {
        Metadata metadata = new Metadata();
        if (fileName != null) {
            metadata.set("resourceName", fileName);
        }
        try (TikaInputStream in = TikaInputStream.get(new ByteArrayInputStream(data))) {
            MediaType type = detector.detect(in, metadata, new ParseContext());
            return type.getBaseType().toString().toLowerCase(Locale.ROOT);
        } catch (Exception e) {
            throw new UnsupportedDocumentException("Could not detect document type");
        }
    }

    public Extraction extract(byte[] data, String fileName) {
        return extract(data, fileName, false);
    }

    /** Like {@link #extract}, and scanned PDF pages are read with OCR when it is available (slow: background use). */
    public Extraction extractWithOcr(byte[] data, String fileName) {
        return extract(data, fileName, true);
    }

    private Extraction extract(byte[] data, String fileName, boolean withOcr) {
        String type = detect(data, fileName);
        if (ZIP.equals(type)) {
            return extractZip(data, withOcr);
        }
        if (!ALLOWED_TYPES.contains(type)) {
            throw new UnsupportedDocumentException("Unsupported document type: " + type);
        }
        BodyContentHandler handler = new BodyContentHandler(MAX_CHARS);
        Metadata metadata = new Metadata();
        boolean truncated = false;
        try (TikaInputStream in = TikaInputStream.get(new ByteArrayInputStream(data))) {
            parser.parse(in, handler, metadata, new ParseContext());
        } catch (Exception e) {
            if (isWriteLimit(e)) {
                truncated = true;
            } else {
                throw new IllegalStateException("Text extraction failed: " + e.getClass().getSimpleName()
                        + (e.getMessage() == null ? "" : ": " + e.getMessage()), e);
            }
        }
        String text = handler.toString().replace('\u0000', ' ');
        Integer pages = null;
        String pageValue = metadata.get("xmpTPg:NPages");
        if (pageValue != null) {
            try {
                pages = Integer.parseInt(pageValue);
            } catch (NumberFormatException ignored) {
                // leave null
            }
        }
        if (withOcr && "application/pdf".equals(type) && !truncated && ocrEnabled()) {
            String scanned = readScannedPages(data);
            if (!scanned.isEmpty()) {
                text = (text.strip() + scanned).strip();
                if (text.length() > MAX_CHARS) {
                    text = text.substring(0, MAX_CHARS);
                    truncated = true;
                }
            }
        }
        return new Extraction(type, text, truncated, pages);
    }

    private boolean ocrEnabled() {
        return ocr != null && ocrMaxPages > 0 && ocr.isAvailable();
    }

    /**
     * OCR text of the PDF's scanned pages, each under a header naming the page, or "" when there are none. Pages
     * with a text layer are left to Tika. Failures are logged and end OCR for the document: the text layer is kept.
     */
    String readScannedPages(byte[] data) {
        StringBuilder out = new StringBuilder();
        int read = 0;
        int skipped = 0;
        try (PDDocument doc = Loader.loadPDF(data)) {
            PDFTextStripper stripper = new PDFTextStripper();
            PDFRenderer renderer = null;
            for (int i = 0; i < doc.getNumberOfPages(); i++) {
                stripper.setStartPage(i + 1);
                stripper.setEndPage(i + 1);
                if (stripper.getText(doc).replaceAll("\\s", "").length() >= SCANNED_PAGE_CHARS) continue;
                if (read >= ocrMaxPages) {
                    skipped++;
                    continue;
                }
                if (renderer == null) renderer = new PDFRenderer(doc);
                BufferedImage image = renderer.renderImageWithDPI(i, ocr.dpi(), ImageType.GRAY);
                String pageText = ocr.readText(image).replace('\u0000', ' ').strip();
                read++;
                if (!pageText.isEmpty()) {
                    out.append("\n\n===== Page ").append(i + 1).append(" (scanned, read by OCR) =====\n").append(pageText);
                }
            }
        } catch (Exception e) {
            log.warn("OCR of scanned PDF pages stopped after {} page(s): {}", read, e.getMessage());
        }
        if (skipped > 0) {
            out.append("\n\n[Scanned pages not read by OCR: ").append(skipped)
                    .append(" (the limit is ").append(ocrMaxPages).append(" per document)]");
        }
        return out.toString();
    }

    /**
     * Extracts the supported documents inside a ZIP pack (one level; nested archives are skipped), each preceded by a
     * header line with its name. Entries are read in memory within the size limits; nothing is written to disk.
     */
    Extraction extractZip(byte[] data) {
        return extractZip(data, false);
    }

    private Extraction extractZip(byte[] data, boolean withOcr) {
        StringBuilder text = new StringBuilder();
        boolean truncated = false;
        int pages = 0;
        boolean anyPages = false;
        int used = 0;
        long total = 0;
        List<String> skipped = new ArrayList<>();
        try (java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(new ByteArrayInputStream(data))) {
            for (java.util.zip.ZipEntry e; (e = zip.getNextEntry()) != null; ) {
                String name = e.getName();
                String base = name.substring(name.lastIndexOf('/') + 1);
                if (e.isDirectory() || base.isEmpty() || base.startsWith(".") || name.startsWith("__MACOSX/")) continue;
                if (used >= ZIP_MAX_ENTRIES) { skipped.add(base + " (too many files)"); continue; }
                byte[] entry = zip.readNBytes((int) ZIP_MAX_ENTRY_BYTES + 1);
                total += entry.length;
                if (entry.length > ZIP_MAX_ENTRY_BYTES) { skipped.add(base + " (too large)"); continue; }
                if (total > ZIP_MAX_TOTAL_BYTES) { skipped.add(base + " (archive too large)"); break; }
                String type;
                try {
                    type = detect(entry, base);
                } catch (UnsupportedDocumentException ex) {
                    skipped.add(base);
                    continue;
                }
                if (!ALLOWED_TYPES.contains(type)) { skipped.add(base); continue; }
                used++;
                try {
                    Extraction inner = extract(entry, base, withOcr);
                    text.append("\n\n===== ").append(base).append(" =====\n").append(inner.text());
                    truncated |= inner.truncated();
                    if (inner.pageCount() != null) { pages += inner.pageCount(); anyPages = true; }
                } catch (RuntimeException ex) {
                    skipped.add(base + " (could not be read)");
                }
                if (text.length() >= MAX_CHARS) { truncated = true; break; }
            }
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Could not read ZIP archive: " + e.getMessage(), e);
        }
        if (used == 0) {
            throw new UnsupportedDocumentException("ZIP archive contains no supported documents"
                    + (skipped.isEmpty() ? "" : " (" + String.join(", ", skipped.subList(0, Math.min(5, skipped.size()))) + ")"));
        }
        if (!skipped.isEmpty()) {
            text.append("\n\n[Not extracted from the archive: ")
                    .append(String.join(", ", skipped.subList(0, Math.min(20, skipped.size()))))
                    .append(skipped.size() > 20 ? " and " + (skipped.size() - 20) + " more" : "").append("]");
        }
        String out = text.length() > MAX_CHARS ? text.substring(0, MAX_CHARS) : text.toString().strip();
        return new Extraction(ZIP, out, truncated, anyPages ? pages : null);
    }

    private static boolean isWriteLimit(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t.getClass().getSimpleName().contains("WriteLimit")) return true;
        }
        return false;
    }
}

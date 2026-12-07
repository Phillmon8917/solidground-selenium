package io.github.phillmon.selenium.base;

import io.github.phillmon.selenium.modulars.reader.DocumentDownloader;
import io.github.phillmon.selenium.modulars.reader.excel.ExcelReaderActions;
import io.github.phillmon.selenium.modulars.reader.pdf.PdfReaderActions;
import io.github.phillmon.selenium.modulars.reader.text.TextReaderActions;
import io.github.phillmon.selenium.modulars.reader.word.WordReaderActions;
import io.github.phillmon.selenium.utils.features.Features;

/**
 * Groups the document readers (Excel, PDF, text and Word) that share one
 * DocumentDownloader. Each reader is created on first use, and only then
 * is its library (Apache POI or PDFBox) needed on the classpath, so a
 * project that never reads PDFs never needs PDFBox.
 */
public class ReaderActionsContainer {
    private final DocumentDownloader downloader;
    private volatile ExcelReaderActions excel;
    private volatile PdfReaderActions pdf;
    private volatile TextReaderActions text;
    private volatile WordReaderActions word;

    /**
     * @param downloader the downloader every reader uses to fetch documents
     */
    public ReaderActionsContainer(DocumentDownloader downloader) {
        this.downloader = downloader;
    }

    /** @return the Excel reader; needs org.apache.poi:poi-ooxml */
    public ExcelReaderActions excelActions() {
        if (excel == null) {
            synchronized (this) {
                if (excel == null) {
                    Features.POI.require();
                    excel = new ExcelReaderActions(downloader);
                }
            }
        }
        return excel;
    }

    /** @return the PDF reader; needs org.apache.pdfbox:pdfbox 3.x */
    public PdfReaderActions pdfActions() {
        if (pdf == null) {
            synchronized (this) {
                if (pdf == null) {
                    Features.PDFBOX.require();
                    pdf = new PdfReaderActions(downloader);
                }
            }
        }
        return pdf;
    }

    /** @return the plain text reader; needs no extra library */
    public TextReaderActions textActions() {
        if (text == null) {
            synchronized (this) {
                if (text == null) {
                    text = new TextReaderActions(downloader);
                }
            }
        }
        return text;
    }

    /** @return the Word reader; needs org.apache.poi:poi-ooxml */
    public WordReaderActions wordActions() {
        if (word == null) {
            synchronized (this) {
                if (word == null) {
                    Features.POI.require();
                    word = new WordReaderActions(downloader);
                }
            }
        }
        return word;
    }
}

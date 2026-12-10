package com.bank.service;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import com.bank.model.Transaction;

/**
 * Draws a statement as a table on A4 pages, starting a new page when one is full.
 * Every value is a date, type name, number or account number, so the built-in Helvetica font can show it.
 */
final class StatementPdf {

    private static final float MARGIN = 50;
    private static final float ROW_HEIGHT = 16;
    private static final float TITLE_SIZE = 14;
    private static final float TEXT_SIZE = 9;
    private static final float[] COLUMN_X = {50, 160, 235, 320, 400, 480};

    private StatementPdf() {
    }

    static void write(String accountNumber, LocalDate from, LocalDate to, List<Transaction> rows, Path file)
            throws IOException {
        PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        try (PDDocument document = new PDDocument()) {
            int next = 0;
            do {
                PDPage page = new PDPage(PDRectangle.A4);
                document.addPage(page);
                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    float y = page.getMediaBox().getHeight() - MARGIN;
                    if (document.getNumberOfPages() == 1) {
                        text(content, bold, TITLE_SIZE, MARGIN, y, "Apex Bank - Account statement");
                        y -= ROW_HEIGHT * 1.5f;
                        text(content, regular, TEXT_SIZE + 1, MARGIN, y, "Account " + accountNumber + "    "
                                + from + " to " + to + "    " + rows.size() + " transactions");
                        y -= ROW_HEIGHT * 1.5f;
                    }
                    row(content, bold, y, ReportService.COLUMNS);
                    y -= ROW_HEIGHT;
                    while (next < rows.size() && y > MARGIN) {
                        row(content, regular, y, ReportService.cells(rows.get(next)));
                        next++;
                        y -= ROW_HEIGHT;
                    }
                }
            } while (next < rows.size());
            document.save(file.toFile());
        }
    }

    private static void row(PDPageContentStream content, PDType1Font font, float y, List<String> cells)
            throws IOException {
        for (int i = 0; i < cells.size(); i++) {
            text(content, font, TEXT_SIZE, COLUMN_X[i], y, cells.get(i));
        }
    }

    private static void text(PDPageContentStream content, PDType1Font font, float size, float x, float y,
                             String value) throws IOException {
        content.beginText();
        content.setFont(font, size);
        content.newLineAtOffset(x, y);
        content.showText(value);
        content.endText();
    }
}

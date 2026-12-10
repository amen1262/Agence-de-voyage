package com.agency.service;

import com.agency.exception.BusinessException;
import com.agency.model.StatisticsReport;
import com.agency.model.User;
import com.agency.model.enums.Role;
import com.agency.security.SessionManager;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class StatisticsExportService {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("MM/yyyy");
    private static final float LEFT = 48;
    private static final float RIGHT = PDRectangle.A4.getWidth() - LEFT;

    public void exportCsv(StatisticsReport report, LocalDate from, LocalDate to, Path destination)
            throws IOException {
        requireAdmin();
        validate(report, from, to, destination, ".csv");

        StringBuilder csv = new StringBuilder("\uFEFF");
        appendCsvRow(csv, "Statistiques commerciales");
        appendCsvRow(csv, "Période", DATE_FORMAT.format(from), DATE_FORMAT.format(to));
        appendCsvRow(csv);
        appendCsvRow(csv, "Indicateur", "Valeur");
        appendCsvRow(csv, "Réservations", Long.toString(report.summary().reservationCount()));
        appendCsvRow(csv, "Réservations confirmées", Long.toString(report.summary().confirmedReservationCount()));
        appendCsvRow(csv, "Réservations annulées", Long.toString(report.summary().cancelledReservationCount()));
        appendCsvRow(csv, "Montant réservé (TND)", formatCsvAmount(report.summary().reservedAmount()));
        appendCsvRow(csv, "Montant encaissé (TND)", formatCsvAmount(report.summary().receivedAmount()));
        appendCsvRow(csv);
        appendCsvRow(csv, "Ventes par destination");
        appendCsvRow(csv, "Destination", "Réservations", "Places réservées",
                "Montant réservé (TND)", "Montant encaissé (TND)");
        for (StatisticsReport.DestinationSales sales : report.destinationSales()) {
            appendCsvRow(csv, sales.destination(), Long.toString(sales.reservationCount()),
                    Long.toString(sales.placesReserved()), formatCsvAmount(sales.reservedAmount()),
                    formatCsvAmount(sales.receivedAmount()));
        }
        appendCsvRow(csv);
        appendCsvRow(csv, "Évolution mensuelle");
        appendCsvRow(csv, "Mois", "Montant réservé (TND)", "Montant encaissé (TND)");
        for (StatisticsReport.MonthlySales sales : report.monthlySales()) {
            appendCsvRow(csv, MONTH_FORMAT.format(java.time.YearMonth.parse(sales.month())),
                    formatCsvAmount(sales.reservedAmount()), formatCsvAmount(sales.receivedAmount()));
        }

        createParentDirectory(destination);
        Files.writeString(destination, csv);
    }

    public void exportPdf(StatisticsReport report, LocalDate from, LocalDate to, Path destination)
            throws IOException {
        requireAdmin();
        validate(report, from, to, destination, ".pdf");
        createParentDirectory(destination);

        try (PDDocument document = new PDDocument()) {
            PdfReportPage page = new PdfReportPage(document, from, to);
            page.section("RÉSUMÉ");
            page.line("Nombre de réservations : " + report.summary().reservationCount());
            page.line("Réservations confirmées : " + report.summary().confirmedReservationCount());
            page.line("Réservations annulées : " + report.summary().cancelledReservationCount());
            page.line("Montant réservé : " + formatPdfAmount(report.summary().reservedAmount()));
            page.line("Montant encaissé : " + formatPdfAmount(report.summary().receivedAmount()));

            page.section("VENTES PAR DESTINATION");
            if (report.destinationSales().isEmpty()) {
                page.line("Aucune réservation pour cette période.");
            }
            for (StatisticsReport.DestinationSales sales : report.destinationSales()) {
                page.line(sales.destination(), true);
                page.line("Réservations : " + sales.reservationCount()
                        + " | Places réservées : " + sales.placesReserved());
                page.line("Montant réservé : " + formatPdfAmount(sales.reservedAmount())
                        + " | Montant encaissé : " + formatPdfAmount(sales.receivedAmount()));
                page.gap(6);
            }

            page.section("ÉVOLUTION MENSUELLE");
            if (report.monthlySales().isEmpty()) {
                page.line("Aucune donnée mensuelle pour cette période.");
            }
            for (StatisticsReport.MonthlySales sales : report.monthlySales()) {
                page.line(MONTH_FORMAT.format(java.time.YearMonth.parse(sales.month()))
                        + " | Montant réservé : " + formatPdfAmount(sales.reservedAmount())
                        + " | Montant encaissé : " + formatPdfAmount(sales.receivedAmount()));
            }
            page.finish();
            document.save(destination.toFile());
        }
    }

    private void validate(StatisticsReport report, LocalDate from, LocalDate to,
                          Path destination, String extension) {
        if (report == null || report.summary() == null || from == null || to == null || from.isAfter(to)) {
            throw new BusinessException("Les données du rapport statistique sont invalides.");
        }
        if (destination == null || destination.getFileName() == null
                || !destination.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(extension)) {
            throw new BusinessException("Choisissez une destination de fichier " + extension + " valide.");
        }
    }

    private void requireAdmin() {
        User user = SessionManager.getCurrentUser();
        if (user == null || !user.isActive()) {
            throw new BusinessException("Vous devez être connecté avec un compte actif.");
        }
        if (user.getRole() != Role.ADMIN) {
            throw new BusinessException("Seuls les administrateurs peuvent exporter les statistiques.");
        }
    }

    private void createParentDirectory(Path destination) throws IOException {
        Path parent = destination.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
    }

    private void appendCsvRow(StringBuilder csv, String... values) {
        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                csv.append(';');
            }
            String value = protectSpreadsheetFormula(values[i]);
            csv.append('"').append(value.replace("\"", "\"\"")).append('"');
        }
        csv.append("\r\n");
    }

    private String protectSpreadsheetFormula(String value) {
        String trimmed = value.stripLeading();
        if (!trimmed.isEmpty() && "=+-@".indexOf(trimmed.charAt(0)) >= 0) {
            return "'" + value;
        }
        return value;
    }

    private String formatCsvAmount(BigDecimal amount) {
        return amount.setScale(2).toPlainString().replace('.', ',');
    }

    private String formatPdfAmount(BigDecimal amount) {
        NumberFormat format = NumberFormat.getNumberInstance(Locale.FRANCE);
        format.setMinimumFractionDigits(2);
        format.setMaximumFractionDigits(2);
        return format.format(amount).replace('\u00A0', ' ').replace('\u202F', ' ') + " TND";
    }

    private static final class PdfReportPage {

        private static final float BOTTOM = 52;
        private static final float LINE_HEIGHT = 16;

        private final PDDocument document;
        private final LocalDate from;
        private final LocalDate to;
        private final PDFont regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        private final PDFont bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        private PDPageContentStream stream;
        private float y;
        private int pageNumber;

        private PdfReportPage(PDDocument document, LocalDate from, LocalDate to) throws IOException {
            this.document = document;
            this.from = from;
            this.to = to;
            startPage();
        }

        private void section(String title) throws IOException {
            ensureSpace(32);
            y -= 8;
            writeText(title, LEFT, y, bold, 12);
            y -= 10;
            stream.moveTo(LEFT, y);
            stream.lineTo(RIGHT, y);
            stream.stroke();
            y -= 14;
        }

        private void line(String value) throws IOException {
            line(value, false);
        }

        private void line(String value, boolean emphasized) throws IOException {
            PDFont font = emphasized ? bold : regular;
            float fontSize = emphasized ? 11 : 10;
            for (String wrapped : wrap(value, RIGHT - LEFT, font, fontSize)) {
                ensureSpace(LINE_HEIGHT);
                writeText(wrapped, LEFT, y, font, fontSize);
                y -= LINE_HEIGHT;
            }
        }

        private void gap(float amount) {
            y -= amount;
        }

        private void finish() throws IOException {
            closePage();
        }

        private List<String> wrap(String value, float maxWidth, PDFont font, float fontSize)
                throws IOException {
            value = supportedText(value, font);
            List<String> lines = new ArrayList<>();
            StringBuilder line = new StringBuilder();
            for (String word : value.split("\\s+")) {
                String candidate = line.isEmpty() ? word : line + " " + word;
                if (font.getStringWidth(candidate) * fontSize / 1000 <= maxWidth) {
                    line.setLength(0);
                    line.append(candidate);
                    continue;
                }
                if (!line.isEmpty()) {
                    lines.add(line.toString());
                    line.setLength(0);
                }
                StringBuilder part = new StringBuilder();
                for (int i = 0; i < word.length(); i++) {
                    String next = part.toString() + word.charAt(i);
                    if (!part.isEmpty() && font.getStringWidth(next) * fontSize / 1000 > maxWidth) {
                        lines.add(part.toString());
                        part.setLength(0);
                    }
                    part.append(word.charAt(i));
                }
                line.append(part);
            }
            if (!line.isEmpty()) {
                lines.add(line.toString());
            }
            return lines;
        }

        private String supportedText(String value, PDFont font) {
            StringBuilder supported = new StringBuilder();
            value.codePoints().forEach(codePoint -> {
                String character = new String(Character.toChars(codePoint));
                try {
                    font.encode(character);
                    supported.append(character);
                } catch (IOException | IllegalArgumentException exception) {
                    supported.append('?');
                }
            });
            return supported.toString();
        }

        private void ensureSpace(float height) throws IOException {
            if (y - height < BOTTOM) {
                closePage();
                startPage();
            }
        }

        private void startPage() throws IOException {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            stream = new PDPageContentStream(document, page);
            pageNumber++;
            y = page.getMediaBox().getHeight() - 48;
            writeText("AGENCE DE VOYAGES", LEFT, y, bold, 10);
            y -= 22;
            writeText("STATISTIQUES COMMERCIALES", LEFT, y, bold, 18);
            y -= 20;
            writeText("Période du " + DATE_FORMAT.format(from) + " au " + DATE_FORMAT.format(to),
                    LEFT, y, regular, 10);
            y -= 12;
            stream.moveTo(LEFT, y);
            stream.lineTo(RIGHT, y);
            stream.stroke();
            y -= 18;
        }

        private void closePage() throws IOException {
            writeText("Page " + pageNumber, LEFT, 30, regular, 8);
            stream.close();
        }

        private void writeText(String value, float x, float baseline, PDFont font, float fontSize)
                throws IOException {
            stream.beginText();
            stream.setFont(font, fontSize);
            stream.newLineAtOffset(x, baseline);
            stream.showText(value);
            stream.endText();
        }
    }
}

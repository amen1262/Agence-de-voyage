package com.agency.service;

import com.agency.exception.BusinessException;
import com.agency.model.Payment;
import com.agency.model.Reservation;
import com.agency.model.User;
import com.agency.model.enums.PaymentMethod;
import com.agency.security.SessionManager;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public class InvoiceService {

    private static final float PAGE_WIDTH = PDRectangle.A4.getWidth();
    private static final float LEFT = 48;
    private static final float RIGHT = PAGE_WIDTH - LEFT;
    private static final float BOTTOM = 52;
    private static final float LINE_HEIGHT = 17;
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    public void generateInvoice(Reservation reservation, List<Payment> payments, Path destination)
            throws IOException {
        requireAuthenticatedUser();
        validateInvoiceData(reservation, payments, destination);
        Path parent = destination.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        BigDecimal paid = payments.stream()
                .map(Payment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        try (PDDocument document = new PDDocument()) {
            InvoicePage page = new InvoicePage(document, reservation.getId());
            addInvoiceContent(page, reservation, payments, paid);
            page.finish();
            document.save(destination.toFile());
        }
    }

    private void addInvoiceContent(InvoicePage page, Reservation reservation,
                                   List<Payment> payments, BigDecimal paid) throws IOException {
        page.paragraph("FACTURE", LEFT, RIGHT - LEFT,
                page.boldFont(), 22, LINE_HEIGHT);
        page.paragraph("Référence : F-" + reservation.getId(), LEFT, RIGHT - LEFT,
                page.regularFont(), 11, LINE_HEIGHT);
        page.paragraph("Émise le : " + DATE_TIME_FORMAT.format(LocalDateTime.now()), LEFT, RIGHT - LEFT,
                page.regularFont(), 10, LINE_HEIGHT);
        page.gap(12);

        page.section("CLIENT");
        page.paragraph(reservation.getClientName(), LEFT, RIGHT - LEFT,
                page.boldFont(), 11, LINE_HEIGHT);
        page.paragraph("Téléphone : " + nullToLabel(reservation.getClientPhone()), LEFT, RIGHT - LEFT,
                page.regularFont(), 10, LINE_HEIGHT);
        page.paragraph("E-mail : " + nullToLabel(reservation.getClientEmail()), LEFT, RIGHT - LEFT,
                page.regularFont(), 10, LINE_HEIGHT);
        if (reservation.getClientAddress() != null && !reservation.getClientAddress().isBlank()) {
            page.paragraph("Adresse : " + reservation.getClientAddress(), LEFT, RIGHT - LEFT,
                    page.regularFont(), 10, LINE_HEIGHT);
        }
        page.gap(10);

        page.section("VOYAGE");
        page.labelValue("Destination", reservation.getDestination());
        page.labelValue("Départ", formatDate(reservation.getDepartureDate()));
        page.labelValue("Retour", formatDate(reservation.getReturnDate()));
        page.labelValue("Places réservées", Integer.toString(reservation.getNumberOfPlaces()));
        page.labelValue("Tarif par personne", formatAmount(reservation.getUnitPriceAtBooking()));
        page.gap(10);

        page.section("RÉCAPITULATIF");
        page.labelValue("Montant total", formatAmount(reservation.getTotalAmount()));
        page.labelValue("Statut de la réservation",
                reservation.getStatus() == com.agency.model.enums.ReservationStatus.CONFIRMED
                        ? "Confirmée" : "Annulée");
        page.gap(10);

        page.section("PAIEMENTS ENREGISTRÉS");
        if (payments.isEmpty()) {
            page.paragraph("Aucun paiement enregistré.", LEFT, RIGHT - LEFT,
                    page.regularFont(), 10, LINE_HEIGHT);
        } else {
            page.paymentHeader();
            for (Payment payment : payments) {
                page.paymentRow(DATE_TIME_FORMAT.format(payment.getPaymentDate()),
                        paymentMethodLabel(payment.getMethod()), formatAmount(payment.getAmount()));
            }
        }
        page.gap(8);
        page.labelValue("Total payé", formatAmount(paid));
        page.labelValue("Solde restant", formatAmount(reservation.getTotalAmount().subtract(paid)));
        page.gap(16);
        page.paragraph("Document généré par l'agence de voyages.", LEFT, RIGHT - LEFT,
                page.regularFont(), 9, LINE_HEIGHT);
    }

    private void validateInvoiceData(Reservation reservation, List<Payment> payments, Path destination) {
        if (reservation == null || reservation.getId() <= 0
                || reservation.getClientName() == null || reservation.getDestination() == null
                || reservation.getDepartureDate() == null || reservation.getReturnDate() == null
                || reservation.getUnitPriceAtBooking() == null || reservation.getTotalAmount() == null
                || reservation.getNumberOfPlaces() <= 0 || reservation.getStatus() == null) {
            throw new BusinessException("Les données de la réservation sont incomplètes pour générer la facture.");
        }
        if (payments == null || payments.stream().anyMatch(payment -> payment == null
                || payment.getAmount() == null || payment.getAmount().signum() <= 0
                || payment.getPaymentDate() == null || payment.getMethod() == null)) {
            throw new BusinessException("L'historique des paiements contient des données invalides.");
        }
        BigDecimal paid = payments.stream()
                .map(Payment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (paid.compareTo(reservation.getTotalAmount()) > 0) {
            throw new BusinessException("Le total des paiements dépasse le montant de la réservation.");
        }
        if (destination == null || destination.getFileName() == null
                || !destination.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            throw new BusinessException("Choisissez une destination de fichier PDF valide.");
        }
    }

    private User requireAuthenticatedUser() {
        User user = SessionManager.getCurrentUser();
        if (user == null || !user.isActive()) {
            throw new BusinessException("Vous devez être connecté avec un compte actif pour générer une facture.");
        }
        return user;
    }

    private String nullToLabel(String value) {
        return value == null || value.isBlank() ? "Non renseigné" : value;
    }

    private String formatDate(LocalDate date) {
        return DATE_FORMAT.format(date);
    }

    private String formatAmount(BigDecimal amount) {
        NumberFormat format = NumberFormat.getNumberInstance(Locale.FRANCE);
        format.setMinimumFractionDigits(2);
        format.setMaximumFractionDigits(2);
        return format.format(amount).replace('\u00A0', ' ').replace('\u202F', ' ') + " TND";
    }

    private String paymentMethodLabel(PaymentMethod method) {
        return switch (method) {
            case CASH -> "Espèces";
            case CARD -> "Carte";
            case BANK_TRANSFER -> "Virement";
            case CHEQUE -> "Chèque";
        };
    }

    private static final class InvoicePage {

        private final PDDocument document;
        private final int reservationId;
        private final PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        private final PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        private PDPage page;
        private PDPageContentStream stream;
        private float y;
        private int pageNumber;

        private InvoicePage(PDDocument document, int reservationId) throws IOException {
            this.document = document;
            this.reservationId = reservationId;
            startPage();
        }

        private PDType1Font regularFont() {
            return regular;
        }

        private PDType1Font boldFont() {
            return bold;
        }

        private void section(String title) throws IOException {
            ensureSpace(28);
            y -= 5;
            text(title, LEFT, y, bold, 11);
            y -= 8;
            stream.moveTo(LEFT, y);
            stream.lineTo(RIGHT, y);
            stream.stroke();
            y -= 13;
        }

        private void labelValue(String label, String value) throws IOException {
            paragraph(label + " : " + value, LEFT, RIGHT - LEFT, regular, 10, LINE_HEIGHT);
        }

        private void paymentHeader() throws IOException {
            ensureSpace(LINE_HEIGHT * 2);
            text("Date", LEFT, y, bold, 9);
            text("Mode de paiement", LEFT + 190, y, bold, 9);
            text("Montant", RIGHT - 100, y, bold, 9);
            y -= LINE_HEIGHT;
            stream.moveTo(LEFT, y + 5);
            stream.lineTo(RIGHT, y + 5);
            stream.stroke();
        }

        private void paymentRow(String date, String method, String amount) throws IOException {
            ensureSpace(LINE_HEIGHT);
            text(date, LEFT, y, regular, 9);
            text(method, LEFT + 190, y, regular, 9);
            text(amount, RIGHT - 100, y, regular, 9);
            y -= LINE_HEIGHT;
        }

        private void paragraph(String value, float x, float width, PDType1Font font,
                               float fontSize, float lineHeight) throws IOException {
            for (String line : wrap(value, width, font, fontSize)) {
                ensureSpace(lineHeight);
                text(line, x, y, font, fontSize);
                y -= lineHeight;
            }
        }

        private void gap(float amount) {
            y -= amount;
        }

        private void text(String value, float x, float baseline, PDType1Font font,
                          float fontSize) throws IOException {
            stream.beginText();
            stream.setFont(font, fontSize);
            stream.newLineAtOffset(x, baseline);
            stream.showText(value);
            stream.endText();
        }

        private List<String> wrap(String value, float maxWidth, PDType1Font font,
                                  float fontSize) throws IOException {
            Objects.requireNonNull(value, "value");
            String[] words = value.split("\\s+");
            java.util.ArrayList<String> lines = new java.util.ArrayList<>();
            StringBuilder line = new StringBuilder();
            for (String word : words) {
                String candidate = line.isEmpty() ? word : line + " " + word;
                if (!line.isEmpty() && font.getStringWidth(candidate) * fontSize / 1000 > maxWidth) {
                    lines.add(line.toString());
                    line.setLength(0);
                    line.append(word);
                } else {
                    line.setLength(0);
                    line.append(candidate);
                }
            }
            if (!line.isEmpty()) {
                lines.add(line.toString());
            }
            return lines;
        }

        private void ensureSpace(float height) throws IOException {
            if (y - height < BOTTOM) {
                closePage();
                startPage();
            }
        }

        private void startPage() throws IOException {
            page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            stream = new PDPageContentStream(document, page);
            pageNumber++;
            y = page.getMediaBox().getHeight() - 52;
            text("AGENCE DE VOYAGES", LEFT, y, bold, 10);
            text("Facture F-" + reservationId, RIGHT - 120, y, regular, 10);
            y -= 18;
            stream.moveTo(LEFT, y);
            stream.lineTo(RIGHT, y);
            stream.stroke();
            y -= 26;
        }

        private void closePage() throws IOException {
            text("Réservation F-" + reservationId + "  |  Page " + pageNumber,
                    LEFT, 30, regular, 8);
            stream.close();
        }

        private void finish() throws IOException {
            closePage();
        }
    }
}

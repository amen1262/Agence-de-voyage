package com.agency.controller.reservation;

import com.agency.exception.BusinessException;
import com.agency.exception.DataAccessException;
import com.agency.model.Payment;
import com.agency.model.Reservation;
import com.agency.model.enums.ReservationStatus;
import com.agency.service.InvoiceService;
import com.agency.service.PaymentService;
import com.agency.service.ReservationService;
import com.agency.util.NavigationUtil;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

public class ReservationDetailsController {

    private static final Logger LOGGER = Logger.getLogger(ReservationDetailsController.class.getName());
    private static final String PAYMENT_FORM = "/com/agency/view/reservations/payment-form.fxml";
    private final ReservationService reservationService = new ReservationService();
    private final PaymentService paymentService = new PaymentService();
    private final InvoiceService invoiceService = new InvoiceService();
    private final ObservableList<Payment> payments = FXCollections.observableArrayList();
    private Reservation reservation;
    private boolean loading;
    private boolean detailsLoaded;
    private boolean generatingInvoice;

    @FXML
    private Label titleLabel;

    @FXML
    private Label clientLabel;

    @FXML
    private Label voyageLabel;

    @FXML
    private Label placesLabel;

    @FXML
    private Label statusLabel;

    @FXML
    private Label totalLabel;

    @FXML
    private Label paidLabel;

    @FXML
    private Label balanceLabel;

    @FXML
    private Label errorLabel;

    @FXML
    private Button addPaymentButton;

    @FXML
    private Button invoiceButton;

    @FXML
    private Button refreshButton;

    @FXML
    private TableView<Payment> paymentTable;

    @FXML
    private TableColumn<Payment, Integer> paymentIdColumn;

    @FXML
    private TableColumn<Payment, LocalDateTime> paymentDateColumn;

    @FXML
    private TableColumn<Payment, BigDecimal> paymentAmountColumn;

    @FXML
    private TableColumn<Payment, com.agency.model.enums.PaymentMethod> paymentMethodColumn;

    @FXML
    private void initialize() {
        paymentTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        paymentIdColumn.setCellValueFactory(new PropertyValueFactory<>("id"));
        paymentDateColumn.setCellValueFactory(new PropertyValueFactory<>("paymentDate"));
        paymentAmountColumn.setCellValueFactory(new PropertyValueFactory<>("amount"));
        paymentMethodColumn.setCellValueFactory(new PropertyValueFactory<>("method"));
        paymentTable.setItems(payments);
        addPaymentButton.setVisible(false);
        addPaymentButton.setManaged(false);
        invoiceButton.setDisable(true);
    }

    public void setReservation(Reservation reservation) {
        this.reservation = Objects.requireNonNull(reservation, "reservation");
        titleLabel.setText("Réservation #" + reservation.getId());
        loadDetails();
    }

    @FXML
    private void addPayment() {
        if (reservation == null || loading || reservation.getStatus() != ReservationStatus.CONFIRMED) {
            return;
        }
        try {
            Parent form = NavigationUtil.load(PAYMENT_FORM, PaymentFormController.class, controller -> {
                controller.setOnSaved(payment -> loadDetails());
                controller.setReservation(reservation);
            });
            Stage dialog = new Stage();
            dialog.initOwner(paymentTable.getScene().getWindow());
            dialog.initModality(Modality.WINDOW_MODAL);
            dialog.setTitle("Enregistrer un paiement");
            dialog.setMinWidth(430);
            dialog.setMinHeight(330);
            dialog.setScene(new Scene(form));
            dialog.showAndWait();
        } catch (IOException | RuntimeException exception) {
            LOGGER.log(Level.SEVERE, "Impossible d'ouvrir le formulaire de paiement.", exception);
            errorLabel.setText("Le formulaire de paiement n'a pas pu être ouvert.");
        }
    }

    @FXML
    private void refreshDetails() {
        loadDetails();
    }

    @FXML
    private void generateInvoice() {
        if (reservation == null || !detailsLoaded || loading || generatingInvoice) {
            return;
        }
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Enregistrer la facture");
        fileChooser.setInitialFileName("facture-reservation-" + reservation.getId() + ".pdf");
        fileChooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Document PDF", "*.pdf"));
        File selectedFile = fileChooser.showSaveDialog(invoiceButton.getScene().getWindow());
        if (selectedFile == null) {
            return;
        }
        File destination = selectedFile;
        if (!destination.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".pdf")) {
            destination = new File(destination.getParentFile(), destination.getName() + ".pdf");
        }
        Path outputPath = destination.toPath();
        Reservation invoiceReservation = reservation;
        List<Payment> invoicePayments = List.copyOf(payments);
        generatingInvoice = true;
        setBusy(true);
        Task<Path> task = new Task<>() {
            @Override
            protected Path call() throws IOException {
                invoiceService.generateInvoice(invoiceReservation, invoicePayments, outputPath);
                return outputPath;
            }
        };
        task.setOnSucceeded(event -> {
            generatingInvoice = false;
            setBusy(false);
            Alert alert = new Alert(Alert.AlertType.INFORMATION,
                    "La facture a été enregistrée dans :\n" + task.getValue(), ButtonType.OK);
            alert.setTitle("Facture générée");
            alert.setHeaderText("Le document PDF est prêt.");
            alert.initOwner(invoiceButton.getScene().getWindow());
            alert.showAndWait();
        });
        task.setOnFailed(event -> {
            generatingInvoice = false;
            setBusy(false);
            Throwable failure = task.getException();
            if (failure instanceof BusinessException) {
                errorLabel.setText(failure.getMessage());
            } else if (failure instanceof IOException) {
                LOGGER.log(Level.WARNING, "Impossible d'écrire la facture PDF.", failure);
                errorLabel.setText("La facture n'a pas pu être enregistrée à cet emplacement.");
            } else {
                LOGGER.log(Level.SEVERE, "Erreur inattendue lors de la génération de la facture.", failure);
                errorLabel.setText("Une erreur inattendue est survenue pendant la génération de la facture.");
            }
        });
        Thread thread = new Thread(task, "reservation-invoice");
        thread.setDaemon(true);
        thread.start();
    }

    private void loadDetails() {
        if (reservation == null || loading) {
            return;
        }
        loading = true;
        detailsLoaded = false;
        setBusy(true);
        errorLabel.setText("");
        int reservationId = reservation.getId();
        Task<ReservationDetails> task = new Task<>() {
            @Override
            protected ReservationDetails call() {
                Reservation current = reservationService.findReservationById(reservationId)
                        .orElseThrow(() -> new BusinessException("Réservation introuvable."));
                return new ReservationDetails(current, paymentService.findPaymentsForReservation(reservationId));
            }
        };
        task.setOnSucceeded(event -> {
            loading = false;
            ReservationDetails details = task.getValue();
            reservation = details.reservation();
            payments.setAll(details.payments());
            detailsLoaded = true;
            setBusy(false);
            updateSummary(details.reservation(), details.payments());
        });
        task.setOnFailed(event -> {
            loading = false;
            setBusy(false);
            Throwable failure = task.getException();
            if (failure instanceof BusinessException) {
                errorLabel.setText(failure.getMessage());
            } else if (failure instanceof DataAccessException) {
                LOGGER.log(Level.WARNING, "Erreur de lecture des détails de réservation.", failure);
                errorLabel.setText("Impossible de charger les paiements. Vérifiez la base de données.");
            } else {
                LOGGER.log(Level.SEVERE, "Erreur inattendue lors du chargement des détails.", failure);
                errorLabel.setText("Une erreur inattendue est survenue.");
            }
        });
        Thread thread = new Thread(task, "reservation-details");
        thread.setDaemon(true);
        thread.start();
    }

    private void updateSummary(Reservation current, List<Payment> reservationPayments) {
        titleLabel.setText("Réservation #" + current.getId());
        clientLabel.setText("Client : " + current.getClientName());
        voyageLabel.setText("Voyage : " + current.getDestination());
        placesLabel.setText("Places : " + current.getNumberOfPlaces()
                + " | Tarif réservé : " + current.getUnitPriceAtBooking().toPlainString());
        statusLabel.setText("Statut : " + current.getStatus());
        totalLabel.setText(current.getTotalAmount().toPlainString());
        BigDecimal paid = reservationPayments.stream()
                .map(Payment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        paidLabel.setText(paid.toPlainString());
        BigDecimal balance = current.getTotalAmount().subtract(paid);
        balanceLabel.setText(balance.toPlainString());
        addPaymentButton.setVisible(current.getStatus() == ReservationStatus.CONFIRMED
                && balance.signum() > 0);
        addPaymentButton.setManaged(addPaymentButton.isVisible());
    }

    private void setBusy(boolean busy) {
        refreshButton.setDisable(busy);
        addPaymentButton.setDisable(busy);
        paymentTable.setDisable(busy);
        invoiceButton.setDisable(busy || !detailsLoaded);
        if (busy) {
            addPaymentButton.setVisible(false);
            addPaymentButton.setManaged(false);
        }
    }

    private record ReservationDetails(Reservation reservation, List<Payment> payments) {
    }
}

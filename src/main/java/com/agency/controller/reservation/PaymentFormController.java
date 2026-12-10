package com.agency.controller.reservation;

import com.agency.exception.BusinessException;
import com.agency.exception.DataAccessException;
import com.agency.exception.ValidationException;
import com.agency.model.Payment;
import com.agency.model.Reservation;
import com.agency.model.enums.PaymentMethod;
import com.agency.service.PaymentService;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.stage.Stage;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

public class PaymentFormController {

    private static final Logger LOGGER = Logger.getLogger(PaymentFormController.class.getName());
    private static final Pattern AMOUNT_PATTERN = Pattern.compile("[0-9]+([.,][0-9]{1,2})?");
    private final PaymentService paymentService = new PaymentService();
    private Reservation reservation;
    private Consumer<Payment> onSaved = payment -> { };
    private boolean saving;

    @FXML
    private Label reservationLabel;

    @FXML
    private TextField amountField;

    @FXML
    private ComboBox<PaymentMethod> methodComboBox;

    @FXML
    private Button saveButton;

    @FXML
    private Label errorLabel;

    @FXML
    private void initialize() {
        methodComboBox.getItems().setAll(PaymentMethod.values());
        methodComboBox.setValue(PaymentMethod.CASH);
    }

    public void setReservation(Reservation reservation) {
        this.reservation = Objects.requireNonNull(reservation, "reservation");
        reservationLabel.setText("Réservation #" + reservation.getId() + " — "
                + reservation.getClientName() + " — " + reservation.getDestination());
    }

    public void setOnSaved(Consumer<Payment> onSaved) {
        this.onSaved = Objects.requireNonNull(onSaved, "onSaved");
    }

    @FXML
    private void savePayment() {
        errorLabel.setText("");
        if (saving || reservation == null) {
            return;
        }
        BigDecimal amount;
        PaymentMethod method = methodComboBox.getValue();
        try {
            String value = amountField.getText() == null ? "" : amountField.getText().trim();
            if (!AMOUNT_PATTERN.matcher(value).matches()) {
                throw new ValidationException("Saisissez un montant positif avec au plus deux décimales.");
            }
            amount = new BigDecimal(value.replace(',', '.'));
            if (amount.signum() <= 0) {
                throw new ValidationException("Le montant doit être strictement positif.");
            }
            if (amount.compareTo(new BigDecimal("99999999.99")) > 0) {
                throw new ValidationException("Le montant dépasse la limite autorisée.");
            }
            if (method == null) {
                throw new ValidationException("Sélectionnez un mode de paiement.");
            }
        } catch (ValidationException exception) {
            errorLabel.setText(exception.getMessage());
            return;
        }

        saving = true;
        setBusy(true);
        int reservationId = reservation.getId();
        BigDecimal paymentAmount = amount;
        Task<Payment> task = new Task<>() {
            @Override
            protected Payment call() {
                return paymentService.recordPayment(reservationId, paymentAmount, method);
            }
        };
        task.setOnSucceeded(event -> {
            saving = false;
            onSaved.accept(task.getValue());
            close();
        });
        task.setOnFailed(event -> {
            saving = false;
            setBusy(false);
            Throwable failure = task.getException();
            if (failure instanceof BusinessException) {
                errorLabel.setText(failure.getMessage());
            } else if (failure instanceof DataAccessException) {
                LOGGER.log(Level.WARNING, "Erreur d'accès aux données lors de l'enregistrement du paiement.", failure);
                errorLabel.setText("Impossible d'enregistrer le paiement. Vérifiez la base de données.");
            } else {
                LOGGER.log(Level.SEVERE, "Erreur inattendue lors de l'enregistrement du paiement.", failure);
                errorLabel.setText("Une erreur inattendue est survenue.");
            }
        });
        Thread thread = new Thread(task, "payment-save");
        thread.setDaemon(true);
        thread.start();
    }

    @FXML
    private void cancel() {
        close();
    }

    private void setBusy(boolean busy) {
        amountField.setDisable(busy);
        methodComboBox.setDisable(busy);
        saveButton.setDisable(busy);
    }

    private void close() {
        ((Stage) saveButton.getScene().getWindow()).close();
    }
}

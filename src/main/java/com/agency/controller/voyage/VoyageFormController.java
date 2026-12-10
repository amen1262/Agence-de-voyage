package com.agency.controller.voyage;

import com.agency.exception.BusinessException;
import com.agency.exception.DataAccessException;
import com.agency.exception.ValidationException;
import com.agency.model.Voyage;
import com.agency.model.enums.VoyageStatus;
import com.agency.service.VoyageService;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.stage.Stage;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

public class VoyageFormController {

    private static final Logger LOGGER = Logger.getLogger(VoyageFormController.class.getName());
    private static final Pattern PRICE_PATTERN = Pattern.compile("-?[0-9]+([.,][0-9]{1,2})?");
    private final VoyageService voyageService = new VoyageService();
    private Voyage voyage;
    private Consumer<Voyage> onSaved = savedVoyage -> { };

    @FXML
    private TextField destinationField;

    @FXML
    private TextArea descriptionField;

    @FXML
    private DatePicker departureDatePicker;

    @FXML
    private DatePicker returnDatePicker;

    @FXML
    private TextField priceField;

    @FXML
    private TextField capacityField;

    @FXML
    private ComboBox<VoyageStatus> statusComboBox;

    @FXML
    private Button saveButton;

    @FXML
    private Label errorLabel;

    @FXML
    private void initialize() {
        statusComboBox.getItems().setAll(VoyageStatus.values());
        statusComboBox.setValue(VoyageStatus.ACTIVE);
    }

    public void setVoyage(Voyage voyage) {
        this.voyage = voyage;
        if (voyage != null) {
            destinationField.setText(voyage.getDestination());
            descriptionField.setText(voyage.getDescription());
            departureDatePicker.setValue(voyage.getDepartureDate());
            returnDatePicker.setValue(voyage.getReturnDate());
            priceField.setText(voyage.getPrice().toPlainString());
            capacityField.setText(Integer.toString(voyage.getTotalCapacity()));
            statusComboBox.setValue(voyage.getStatus());
        }
    }

    public void setOnSaved(Consumer<Voyage> onSaved) {
        this.onSaved = Objects.requireNonNull(onSaved, "onSaved");
    }

    @FXML
    private void saveVoyage() {
        errorLabel.setText("");
        Voyage formVoyage;
        try {
            formVoyage = readAndValidateForm();
        } catch (ValidationException exception) {
            showError(exception.getMessage());
            return;
        }

        saveButton.setDisable(true);
        Task<Voyage> task = new Task<>() {
            @Override
            protected Voyage call() {
                if (voyage == null) {
                    return voyageService.createVoyage(formVoyage);
                }
                voyageService.updateVoyage(formVoyage);
                return formVoyage;
            }
        };
        task.setOnSucceeded(event -> {
            onSaved.accept(task.getValue());
            close();
        });
        task.setOnFailed(event -> {
            saveButton.setDisable(false);
            Throwable failure = task.getException();
            if (failure instanceof BusinessException) {
                showError(failure.getMessage());
            } else if (failure instanceof DataAccessException) {
                LOGGER.log(Level.WARNING, "Erreur d'accès aux données lors de l'enregistrement du voyage.", failure);
                showError("Impossible d'enregistrer le voyage. Vérifiez la base de données.");
            } else {
                LOGGER.log(Level.SEVERE, "Erreur inattendue lors de l'enregistrement du voyage.", failure);
                showError("Une erreur inattendue est survenue lors de l'enregistrement.");
            }
        });

        Thread thread = new Thread(task, "voyage-save");
        thread.setDaemon(true);
        thread.start();
    }

    @FXML
    private void cancel() {
        close();
    }

    private Voyage readAndValidateForm() {
        String destination = required(destinationField.getText(), "La destination est obligatoire.",
                100, "La destination");
        String description = optional(descriptionField.getText(), 1000, "La description");
        LocalDate departureDate = departureDatePicker.getValue();
        LocalDate returnDate = returnDatePicker.getValue();
        if (departureDate == null || returnDate == null) {
            throw new ValidationException("Les dates de départ et de retour sont obligatoires.");
        }
        if (!returnDate.isAfter(departureDate)) {
            throw new ValidationException("La date de retour doit être postérieure à la date de départ.");
        }

        String priceInput = required(priceField.getText(), "Le prix est obligatoire.", 30, "Le prix");
        if (!PRICE_PATTERN.matcher(priceInput).matches()) {
            throw new ValidationException("Le prix doit être un nombre décimal valide.");
        }
        BigDecimal price;
        try {
            price = new BigDecimal(priceInput.replace(',', '.'));
        } catch (NumberFormatException exception) {
            throw new ValidationException("Le prix doit être un nombre valide.");
        }
        if (price.signum() <= 0) {
            throw new ValidationException("Le prix doit être strictement positif.");
        }
        if (price.scale() > 2) {
            throw new ValidationException("Le prix ne peut pas comporter plus de deux décimales.");
        }
        if (price.compareTo(new BigDecimal("99999999.99")) > 0) {
            throw new ValidationException("Le prix ne peut pas dépasser 99 999 999,99.");
        }

        int capacity;
        try {
            capacity = Integer.parseInt(required(capacityField.getText(),
                    "La capacité maximale est obligatoire.", 10, "La capacité"));
        } catch (NumberFormatException exception) {
            throw new ValidationException("La capacité maximale doit être un nombre entier positif.");
        }
        if (capacity <= 0) {
            throw new ValidationException("La capacité maximale doit être strictement positive.");
        }
        VoyageStatus status = statusComboBox.getValue();
        if (status == null) {
            throw new ValidationException("Sélectionnez un statut pour le voyage.");
        }

        int id = voyage == null ? 0 : voyage.getId();
        int reservedPlaces = voyage == null ? 0 : voyage.getReservedPlaces();
        return new Voyage(id, destination, description, departureDate, returnDate,
                price, capacity, reservedPlaces, status);
    }

    private String required(String value, String emptyMessage, int maxLength, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(emptyMessage);
        }
        String normalized = value.trim();
        if (normalized.length() > maxLength) {
            throw new ValidationException(fieldName + " ne peut pas dépasser " + maxLength + " caractères.");
        }
        return normalized;
    }

    private String optional(String value, int maxLength, String fieldName) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim();
        if (normalized.length() > maxLength) {
            throw new ValidationException(fieldName + " ne peut pas dépasser " + maxLength + " caractères.");
        }
        return normalized;
    }

    private void showError(String message) {
        errorLabel.setText(message);
    }

    private void close() {
        ((Stage) saveButton.getScene().getWindow()).close();
    }
}

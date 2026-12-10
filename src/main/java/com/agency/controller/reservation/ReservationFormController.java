package com.agency.controller.reservation;

import com.agency.exception.BusinessException;
import com.agency.exception.DataAccessException;
import com.agency.exception.ValidationException;
import com.agency.model.Client;
import com.agency.model.Reservation;
import com.agency.model.Voyage;
import com.agency.model.enums.VoyageStatus;
import com.agency.service.ClientService;
import com.agency.service.ReservationService;
import com.agency.service.VoyageService;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import javafx.util.StringConverter;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

public class ReservationFormController {

    private static final Logger LOGGER = Logger.getLogger(ReservationFormController.class.getName());
    private final ReservationService reservationService = new ReservationService();
    private final ClientService clientService = new ClientService();
    private final VoyageService voyageService = new VoyageService();
    private Reservation reservation;
    private Consumer<Reservation> onSaved = savedReservation -> { };
    private boolean choicesLoaded;
    private boolean choicesLoadStarted;
    private boolean saving;

    @FXML
    private ComboBox<Client> clientComboBox;

    @FXML
    private ComboBox<Voyage> voyageComboBox;

    @FXML
    private TextField placesField;

    @FXML
    private Label voyageDetailsLabel;

    @FXML
    private Label amountPreviewLabel;

    @FXML
    private Button saveButton;

    @FXML
    private Label errorLabel;

    @FXML
    private void initialize() {
        clientComboBox.setConverter(new StringConverter<>() {
            @Override
            public String toString(Client client) {
                return client == null ? "" : client.getFirstName() + " " + client.getLastName()
                        + " — " + client.getEmail();
            }

            @Override
            public Client fromString(String value) {
                return null;
            }
        });
        voyageComboBox.setConverter(new StringConverter<>() {
            @Override
            public String toString(Voyage voyage) {
                if (voyage == null) {
                    return "";
                }
                return voyage.getDestination() + " — " + voyage.getDepartureDate()
                        + " — " + voyage.getAvailablePlaces() + " place(s) disponible(s)";
            }

            @Override
            public Voyage fromString(String value) {
                return null;
            }
        });
        voyageComboBox.valueProperty().addListener((observable, oldValue, newValue) -> showVoyageDetails(newValue));
        placesField.textProperty().addListener((observable, oldValue, newValue) -> updateAmountPreview());
    }

    public void setReservation(Reservation reservation) {
        this.reservation = reservation;
        if (reservation != null) {
            placesField.setText(Integer.toString(reservation.getNumberOfPlaces()));
        }
        if (!choicesLoadStarted) {
            choicesLoadStarted = true;
            loadChoices();
        } else {
            selectLoadedChoices();
        }
    }

    public void setOnSaved(Consumer<Reservation> onSaved) {
        this.onSaved = Objects.requireNonNull(onSaved, "onSaved");
    }

    @FXML
    private void saveReservation() {
        errorLabel.setText("");
        if (saving || !choicesLoaded) {
            return;
        }
        int clientId;
        int voyageId;
        int places;
        try {
            Client client = clientComboBox.getValue();
            Voyage voyage = voyageComboBox.getValue();
            if (client == null) {
                throw new ValidationException("Sélectionnez un client.");
            }
            if (voyage == null) {
                throw new ValidationException("Sélectionnez un voyage.");
            }
            clientId = client.getId();
            voyageId = voyage.getId();
            String value = placesField.getText() == null ? "" : placesField.getText().trim();
            if (!value.matches("[0-9]+")) {
                throw new ValidationException("Le nombre de places doit être un entier positif.");
            }
            places = Integer.parseInt(value);
            if (places <= 0) {
                throw new ValidationException("Le nombre de places doit être strictement positif.");
            }
        } catch (ValidationException exception) {
            showError(exception.getMessage());
            return;
        } catch (NumberFormatException exception) {
            showError("Le nombre de places dépasse la valeur maximale autorisée.");
            return;
        }

        saving = true;
        setBusy(true);
        Task<Reservation> task = new Task<>() {
            @Override
            protected Reservation call() {
                if (reservation == null) {
                    return reservationService.createReservation(clientId, voyageId, places);
                }
                return reservationService.updateReservation(reservation.getId(), clientId, voyageId, places);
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
            showFailure(task.getException(), "l'enregistrement de la réservation");
        });
        Thread thread = new Thread(task, "reservation-save");
        thread.setDaemon(true);
        thread.start();
    }

    @FXML
    private void cancel() {
        close();
    }

    private void loadChoices() {
        setBusy(true);
        Task<BookingChoices> task = new Task<>() {
            @Override
            protected BookingChoices call() {
                List<Client> clients = clientService.findAllClients();
                List<Voyage> allVoyages = voyageService.findAllVoyages();
                List<Voyage> availableVoyages = new ArrayList<>();
                for (Voyage voyage : allVoyages) {
                    if (voyage.getStatus() == VoyageStatus.ACTIVE) {
                        availableVoyages.add(voyage);
                    }
                }
                if (reservation != null && availableVoyages.stream()
                        .noneMatch(voyage -> voyage.getId() == reservation.getVoyageId())) {
                    voyageService.findVoyageById(reservation.getVoyageId()).ifPresent(availableVoyages::add);
                }
                return new BookingChoices(clients, availableVoyages);
            }
        };
        task.setOnSucceeded(event -> {
            setBusy(false);
            clientComboBox.getItems().setAll(task.getValue().clients());
            voyageComboBox.getItems().setAll(task.getValue().voyages());
            choicesLoaded = true;
            setBusy(false);
            if (clientComboBox.getItems().isEmpty()) {
                showError("Aucun client n'est enregistré. Ajoutez un client avant la réservation.");
                saveButton.setDisable(true);
                return;
            }
            if (voyageComboBox.getItems().isEmpty()) {
                showError("Aucun voyage actif n'est disponible pour une réservation.");
                saveButton.setDisable(true);
                return;
            }
            selectLoadedChoices();
        });
        task.setOnFailed(event -> {
            setBusy(false);
            showFailure(task.getException(), "le chargement des clients et des voyages");
            saveButton.setDisable(true);
        });
        Thread thread = new Thread(task, "reservation-choices");
        thread.setDaemon(true);
        thread.start();
    }

    private void selectLoadedChoices() {
        if (!choicesLoaded || reservation == null) {
            return;
        }
        clientComboBox.getItems().stream()
                .filter(client -> client.getId() == reservation.getClientId())
                .findFirst().ifPresent(clientComboBox::setValue);
        voyageComboBox.getItems().stream()
                .filter(voyage -> voyage.getId() == reservation.getVoyageId())
                .findFirst().ifPresent(voyageComboBox::setValue);
    }

    private void showVoyageDetails(Voyage voyage) {
        if (voyage == null) {
            voyageDetailsLabel.setText("");
            updateAmountPreview();
            return;
        }
        int currentPlaces = reservation != null && reservation.getVoyageId() == voyage.getId()
                ? reservation.getNumberOfPlaces() : 0;
        voyageDetailsLabel.setText("Départ : " + voyage.getDepartureDate()
                + " | Retour : " + voyage.getReturnDate()
                + " | Tarif actuel : " + voyage.getPrice().toPlainString()
                + " | Places disponibles : " + (voyage.getAvailablePlaces() + currentPlaces));
        updateAmountPreview();
    }

    private void updateAmountPreview() {
        Voyage voyage = voyageComboBox.getValue();
        String places = placesField.getText() == null ? "" : placesField.getText().trim();
        if (voyage == null || !places.matches("[0-9]+")) {
            amountPreviewLabel.setText("");
            return;
        }
        try {
            int numberOfPlaces = Integer.parseInt(places);
            if (numberOfPlaces <= 0) {
                amountPreviewLabel.setText("");
                return;
            }
            BigDecimal unitPrice = reservation != null && reservation.getVoyageId() == voyage.getId()
                    ? reservation.getUnitPriceAtBooking() : voyage.getPrice();
            amountPreviewLabel.setText("Montant estimé : "
                    + unitPrice.multiply(BigDecimal.valueOf(numberOfPlaces)).toPlainString());
        } catch (NumberFormatException exception) {
            amountPreviewLabel.setText("");
        }
    }

    private void setBusy(boolean busy) {
        clientComboBox.setDisable(busy);
        voyageComboBox.setDisable(busy);
        placesField.setDisable(busy);
        saveButton.setDisable(busy || !choicesLoaded);
    }

    private void showFailure(Throwable failure, String operation) {
        if (failure instanceof BusinessException) {
            showError(failure.getMessage());
        } else if (failure instanceof DataAccessException) {
            LOGGER.log(Level.WARNING, "Erreur d'accès aux données pendant " + operation + ".", failure);
            showError("Impossible de terminer l'opération. Vérifiez la base de données.");
        } else {
            LOGGER.log(Level.SEVERE, "Erreur inattendue pendant " + operation + ".", failure);
            showError("Une erreur inattendue est survenue.");
        }
    }

    private void showError(String message) {
        errorLabel.setText(message);
    }

    private void close() {
        ((Stage) saveButton.getScene().getWindow()).close();
    }

    private record BookingChoices(List<Client> clients, List<Voyage> voyages) {
    }
}

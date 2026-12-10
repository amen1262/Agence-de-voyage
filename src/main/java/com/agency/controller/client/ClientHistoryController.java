package com.agency.controller.client;

import com.agency.exception.BusinessException;
import com.agency.exception.DataAccessException;
import com.agency.model.Client;
import com.agency.model.Reservation;
import com.agency.model.enums.ReservationStatus;
import com.agency.service.ClientService;
import javafx.collections.FXCollections;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.cell.PropertyValueFactory;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

public class ClientHistoryController {

    private static final Logger LOGGER = Logger.getLogger(ClientHistoryController.class.getName());
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private final ClientService clientService = new ClientService();
    private boolean loading;
    private int clientId;

    @FXML
    private Label titleLabel;

    @FXML
    private Label clientLabel;

    @FXML
    private Label summaryLabel;

    @FXML
    private Label statusLabel;

    @FXML
    private Button refreshButton;

    @FXML
    private TableView<Reservation> historyTable;

    @FXML
    private TableColumn<Reservation, Integer> idColumn;

    @FXML
    private TableColumn<Reservation, String> destinationColumn;

    @FXML
    private TableColumn<Reservation, LocalDate> departureColumn;

    @FXML
    private TableColumn<Reservation, LocalDate> returnColumn;

    @FXML
    private TableColumn<Reservation, LocalDateTime> reservationDateColumn;

    @FXML
    private TableColumn<Reservation, Integer> placesColumn;

    @FXML
    private TableColumn<Reservation, BigDecimal> unitPriceColumn;

    @FXML
    private TableColumn<Reservation, BigDecimal> totalColumn;

    @FXML
    private TableColumn<Reservation, ReservationStatus> reservationStatusColumn;

    @FXML
    private void initialize() {
        historyTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        idColumn.setCellValueFactory(new PropertyValueFactory<>("id"));
        destinationColumn.setCellValueFactory(new PropertyValueFactory<>("destination"));
        departureColumn.setCellValueFactory(new PropertyValueFactory<>("departureDate"));
        departureColumn.setCellFactory(column -> dateCell());
        returnColumn.setCellValueFactory(new PropertyValueFactory<>("returnDate"));
        returnColumn.setCellFactory(column -> dateCell());
        reservationDateColumn.setCellValueFactory(new PropertyValueFactory<>("reservationDate"));
        reservationDateColumn.setCellFactory(column -> new javafx.scene.control.TableCell<>() {
            @Override
            protected void updateItem(LocalDateTime date, boolean empty) {
                super.updateItem(date, empty);
                setText(empty || date == null ? null : DATE_TIME_FORMAT.format(date));
            }
        });
        placesColumn.setCellValueFactory(new PropertyValueFactory<>("numberOfPlaces"));
        unitPriceColumn.setCellValueFactory(new PropertyValueFactory<>("unitPriceAtBooking"));
        unitPriceColumn.setCellFactory(column -> amountCell());
        totalColumn.setCellValueFactory(new PropertyValueFactory<>("totalAmount"));
        totalColumn.setCellFactory(column -> amountCell());
        reservationStatusColumn.setCellValueFactory(new PropertyValueFactory<>("status"));
        reservationStatusColumn.setCellFactory(column -> new javafx.scene.control.TableCell<>() {
            @Override
            protected void updateItem(ReservationStatus reservationStatus, boolean empty) {
                super.updateItem(reservationStatus, empty);
                setText(empty || reservationStatus == null
                        ? null : reservationStatus == ReservationStatus.CONFIRMED ? "Confirmée" : "Annulée");
            }
        });
    }

    public void setClient(Client client) {
        Objects.requireNonNull(client, "client");
        clientId = client.getId();
        titleLabel.setText("Historique des réservations");
        clientLabel.setText(client.getFirstName() + " " + client.getLastName()
                + "  •  " + client.getEmail());
        loadHistory();
    }

    @FXML
    private void refreshHistory() {
        if (clientId <= 0) {
            return;
        }
        loadHistory();
    }

    private void loadHistory() {
        if (loading) {
            return;
        }
        loading = true;
        refreshButton.setDisable(true);
        statusLabel.setStyle("-fx-text-fill: #53657d;");
        statusLabel.setText("Chargement de l'historique...");
        Task<List<Reservation>> task = new Task<>() {
            @Override
            protected List<Reservation> call() {
                return clientService.findReservationHistory(clientId);
            }
        };
        task.setOnSucceeded(event -> {
            loading = false;
            refreshButton.setDisable(false);
            List<Reservation> reservations = task.getValue();
            historyTable.setItems(FXCollections.observableArrayList(reservations));
            long confirmed = reservations.stream()
                    .filter(reservation -> reservation.getStatus() == ReservationStatus.CONFIRMED)
                    .count();
            long cancelled = reservations.size() - confirmed;
            summaryLabel.setText(reservations.size() + " réservation(s) — "
                    + confirmed + " confirmée(s), " + cancelled + " annulée(s)");
            statusLabel.setText(reservations.isEmpty()
                    ? "Ce client n'a pas encore de réservation."
                    : "Historique complet, y compris les réservations annulées.");
        });
        task.setOnFailed(event -> {
            loading = false;
            refreshButton.setDisable(false);
            Throwable failure = task.getException();
            if (failure instanceof BusinessException) {
                statusLabel.setText(failure.getMessage());
            } else if (failure instanceof DataAccessException) {
                LOGGER.log(Level.WARNING, "Erreur de lecture de l'historique du client.", failure);
                statusLabel.setText("Impossible de charger l'historique. Vérifiez la base de données.");
            } else {
                LOGGER.log(Level.SEVERE, "Erreur inattendue lors du chargement de l'historique.", failure);
                statusLabel.setText("Une erreur inattendue est survenue.");
            }
            statusLabel.setStyle("-fx-text-fill: #b42318;");
        });
        Thread thread = new Thread(task, "client-reservation-history");
        thread.setDaemon(true);
        thread.start();
    }

    private javafx.scene.control.TableCell<Reservation, LocalDate> dateCell() {
        return new javafx.scene.control.TableCell<>() {
            @Override
            protected void updateItem(LocalDate date, boolean empty) {
                super.updateItem(date, empty);
                setText(empty || date == null ? null : DATE_FORMAT.format(date));
            }
        };
    }

    private javafx.scene.control.TableCell<Reservation, BigDecimal> amountCell() {
        return new javafx.scene.control.TableCell<>() {
            @Override
            protected void updateItem(BigDecimal amount, boolean empty) {
                super.updateItem(amount, empty);
                if (empty || amount == null) {
                    setText(null);
                    return;
                }
                NumberFormat format = NumberFormat.getNumberInstance(Locale.FRANCE);
                format.setMinimumFractionDigits(2);
                format.setMaximumFractionDigits(2);
                setText(format.format(amount).replace('\u00A0', ' ').replace('\u202F', ' ') + " TND");
            }
        };
    }
}

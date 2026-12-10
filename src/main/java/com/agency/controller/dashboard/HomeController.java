package com.agency.controller.dashboard;

import com.agency.exception.BusinessException;
import com.agency.exception.DataAccessException;
import com.agency.model.DashboardOverview;
import com.agency.model.Reservation;
import com.agency.model.Voyage;
import com.agency.model.enums.ReservationStatus;
import com.agency.security.SessionManager;
import com.agency.service.DashboardService;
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
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

public class HomeController {

    private static final Logger LOGGER = Logger.getLogger(HomeController.class.getName());
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private final DashboardService dashboardService = new DashboardService();
    private Consumer<DashboardAction> onNavigate = action -> { };
    private boolean loading;

    @FXML
    private Label greetingLabel;

    @FXML
    private Label statusLabel;

    @FXML
    private Button refreshButton;

    @FXML
    private Label clientCountLabel;

    @FXML
    private Label reservationCountLabel;

    @FXML
    private Label voyageCountLabel;

    @FXML
    private TableView<Reservation> reservationTable;

    @FXML
    private TableColumn<Reservation, String> reservationClientColumn;

    @FXML
    private TableColumn<Reservation, String> reservationDestinationColumn;

    @FXML
    private TableColumn<Reservation, LocalDateTime> reservationDateColumn;

    @FXML
    private TableColumn<Reservation, BigDecimal> reservationAmountColumn;

    @FXML
    private TableColumn<Reservation, ReservationStatus> reservationStatusColumn;

    @FXML
    private TableView<Voyage> voyageTable;

    @FXML
    private TableColumn<Voyage, String> voyageDestinationColumn;

    @FXML
    private TableColumn<Voyage, LocalDate> voyageDateColumn;

    @FXML
    private TableColumn<Voyage, Integer> voyageAvailabilityColumn;

    @FXML
    private TableColumn<Voyage, BigDecimal> voyagePriceColumn;

    public void setOnNavigate(Consumer<DashboardAction> onNavigate) {
        this.onNavigate = Objects.requireNonNull(onNavigate, "onNavigate");
    }

    public void setUsername(String username) {
        greetingLabel.setText(username == null || username.isBlank()
                ? "Tableau de bord" : "Bonjour, " + username);
    }

    @FXML
    private void initialize() {
        reservationTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        reservationClientColumn.setCellValueFactory(new PropertyValueFactory<>("clientName"));
        reservationDestinationColumn.setCellValueFactory(new PropertyValueFactory<>("destination"));
        reservationDateColumn.setCellValueFactory(new PropertyValueFactory<>("reservationDate"));
        reservationDateColumn.setCellFactory(column -> new javafx.scene.control.TableCell<>() {
            @Override
            protected void updateItem(LocalDateTime date, boolean empty) {
                super.updateItem(date, empty);
                setText(empty || date == null ? null : DATE_TIME_FORMAT.format(date));
            }
        });
        reservationAmountColumn.setCellValueFactory(new PropertyValueFactory<>("totalAmount"));
        reservationAmountColumn.setCellFactory(column -> new javafx.scene.control.TableCell<>() {
            @Override
            protected void updateItem(BigDecimal amount, boolean empty) {
                super.updateItem(amount, empty);
                setText(empty || amount == null ? null : formatAmount(amount));
            }
        });
        reservationStatusColumn.setCellValueFactory(new PropertyValueFactory<>("status"));
        reservationStatusColumn.setCellFactory(column -> new javafx.scene.control.TableCell<>() {
            @Override
            protected void updateItem(ReservationStatus reservationStatus, boolean empty) {
                super.updateItem(reservationStatus, empty);
                setText(empty || reservationStatus == null
                        ? null : reservationStatus == ReservationStatus.CONFIRMED ? "Confirmée" : "Annulée");
            }
        });
        voyageTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        voyageDestinationColumn.setCellValueFactory(new PropertyValueFactory<>("destination"));
        voyageDateColumn.setCellValueFactory(new PropertyValueFactory<>("departureDate"));
        voyageDateColumn.setCellFactory(column -> new javafx.scene.control.TableCell<>() {
            @Override
            protected void updateItem(LocalDate date, boolean empty) {
                super.updateItem(date, empty);
                setText(empty || date == null ? null : DATE_FORMAT.format(date));
            }
        });
        voyageAvailabilityColumn.setCellValueFactory(new PropertyValueFactory<>("availablePlaces"));
        voyagePriceColumn.setCellValueFactory(new PropertyValueFactory<>("price"));
        voyagePriceColumn.setCellFactory(column -> new javafx.scene.control.TableCell<>() {
            @Override
            protected void updateItem(BigDecimal amount, boolean empty) {
                super.updateItem(amount, empty);
                setText(empty || amount == null ? null : formatAmount(amount));
            }
        });
        loadOverview();
    }

    @FXML
    private void refresh() {
        loadOverview();
    }

    @FXML
    private void showClients() {
        onNavigate.accept(DashboardAction.CLIENTS);
    }

    @FXML
    private void showVoyages() {
        onNavigate.accept(DashboardAction.VOYAGES);
    }

    @FXML
    private void showReservations() {
        onNavigate.accept(DashboardAction.RESERVATIONS);
    }

    private void loadOverview() {
        if (loading) {
            return;
        }
        loading = true;
        refreshButton.setDisable(true);
        statusLabel.setStyle("-fx-text-fill: #53657d;");
        statusLabel.setText("Chargement des données...");
        Task<DashboardOverview> task = new Task<>() {
            @Override
            protected DashboardOverview call() {
                return dashboardService.loadOverview();
            }
        };
        task.setOnSucceeded(event -> {
            loading = false;
            refreshButton.setDisable(false);
            display(task.getValue());
        });
        task.setOnFailed(event -> {
            loading = false;
            refreshButton.setDisable(false);
            Throwable failure = task.getException();
            if (failure instanceof BusinessException) {
                statusLabel.setText(failure.getMessage());
            } else if (failure instanceof DataAccessException) {
                LOGGER.log(Level.WARNING, "Erreur de lecture du tableau de bord.", failure);
                statusLabel.setText("Impossible de charger le tableau de bord. Vérifiez la base de données.");
            } else {
                LOGGER.log(Level.SEVERE, "Erreur inattendue sur le tableau de bord.", failure);
                statusLabel.setText("Une erreur inattendue est survenue.");
            }
            statusLabel.setStyle("-fx-text-fill: #b42318;");
        });
        Thread thread = new Thread(task, "dashboard-overview");
        thread.setDaemon(true);
        thread.start();
    }

    private void display(DashboardOverview overview) {
        DashboardOverview.Summary summary = overview.summary();
        clientCountLabel.setText(Long.toString(summary.clientCount()));
        reservationCountLabel.setText(Long.toString(summary.confirmedReservationCount()));
        voyageCountLabel.setText(Long.toString(summary.activeVoyageCount()));
        reservationTable.setItems(FXCollections.observableArrayList(overview.recentReservations()));
        voyageTable.setItems(FXCollections.observableArrayList(overview.upcomingVoyages()));
        statusLabel.setStyle("-fx-text-fill: #53657d;");
        statusLabel.setText("Données actualisées à l'instant.");
    }

    private String formatAmount(BigDecimal amount) {
        NumberFormat format = NumberFormat.getNumberInstance(Locale.FRANCE);
        format.setMinimumFractionDigits(2);
        format.setMaximumFractionDigits(2);
        return format.format(amount).replace('\u00A0', ' ').replace('\u202F', ' ') + " TND";
    }

    public enum DashboardAction {
        CLIENTS,
        VOYAGES,
        RESERVATIONS
    }
}

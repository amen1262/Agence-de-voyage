package com.agency.controller.reservation;

import com.agency.exception.BusinessException;
import com.agency.exception.DataAccessException;
import com.agency.model.Reservation;
import com.agency.model.enums.ReservationStatus;
import com.agency.service.ReservationService;
import com.agency.util.NavigationUtil;
import javafx.beans.property.ReadOnlyObjectWrapper;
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
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

public class ReservationController {

    private static final Logger LOGGER = Logger.getLogger(ReservationController.class.getName());
    private static final String RESERVATION_FORM = "/com/agency/view/reservations/reservation-form.fxml";
    private static final String RESERVATION_DETAILS = "/com/agency/view/reservations/reservation-details.fxml";
    private final ReservationService reservationService = new ReservationService();
    private final ObservableList<Reservation> reservations = FXCollections.observableArrayList();
    private Task<?> activeTask;

    @FXML
    private TextField searchField;

    @FXML
    private Button searchButton;

    @FXML
    private Button refreshButton;

    @FXML
    private Button addButton;

    @FXML
    private TableView<Reservation> reservationTable;

    @FXML
    private TableColumn<Reservation, Integer> idColumn;

    @FXML
    private TableColumn<Reservation, String> clientColumn;

    @FXML
    private TableColumn<Reservation, String> destinationColumn;

    @FXML
    private TableColumn<Reservation, LocalDateTime> dateColumn;

    @FXML
    private TableColumn<Reservation, Integer> placesColumn;

    @FXML
    private TableColumn<Reservation, BigDecimal> unitPriceColumn;

    @FXML
    private TableColumn<Reservation, BigDecimal> totalColumn;

    @FXML
    private TableColumn<Reservation, ReservationStatus> statusColumn;

    @FXML
    private TableColumn<Reservation, String> agentColumn;

    @FXML
    private TableColumn<Reservation, Reservation> actionsColumn;

    @FXML
    private Label statusLabel;

    @FXML
    private void initialize() {
        reservationTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        idColumn.setCellValueFactory(new PropertyValueFactory<>("id"));
        clientColumn.setCellValueFactory(new PropertyValueFactory<>("clientName"));
        destinationColumn.setCellValueFactory(new PropertyValueFactory<>("destination"));
        dateColumn.setCellValueFactory(new PropertyValueFactory<>("reservationDate"));
        placesColumn.setCellValueFactory(new PropertyValueFactory<>("numberOfPlaces"));
        unitPriceColumn.setCellValueFactory(new PropertyValueFactory<>("unitPriceAtBooking"));
        totalColumn.setCellValueFactory(new PropertyValueFactory<>("totalAmount"));
        statusColumn.setCellValueFactory(new PropertyValueFactory<>("status"));
        agentColumn.setCellValueFactory(new PropertyValueFactory<>("createdByUsername"));
        actionsColumn.setCellValueFactory(data -> new ReadOnlyObjectWrapper<>(data.getValue()));
        reservationTable.setItems(reservations);
        configureActionsColumn();
        searchField.setOnAction(event -> searchReservations());
        loadReservations("");
    }

    @FXML
    private void searchReservations() {
        loadReservations(searchField.getText());
    }

    @FXML
    private void refreshReservations() {
        searchField.clear();
        loadReservations("");
    }

    @FXML
    private void addReservation() {
        openReservationForm(null);
    }

    private void configureActionsColumn() {
        actionsColumn.setCellFactory(column -> new TableCell<>() {
            private final MenuItem detailsItem = new MenuItem("Voir les détails");
            private final MenuItem editItem = new MenuItem("Modifier");
            private final MenuItem cancelItem = new MenuItem("Annuler");
            private final MenuButton actionsMenu = new MenuButton("Actions");

            {
                actionsMenu.getItems().addAll(detailsItem, editItem, cancelItem);
                detailsItem.setOnAction(event -> openReservationDetails(
                        getTableView().getItems().get(getIndex())));
                editItem.setOnAction(event -> openReservationForm(
                        getTableView().getItems().get(getIndex())));
                cancelItem.setOnAction(event -> confirmCancellation(
                        getTableView().getItems().get(getIndex())));
            }

            private void openReservationDetails(Reservation reservation) {
                try {
                    Parent details = NavigationUtil.load(RESERVATION_DETAILS, ReservationDetailsController.class,
                            controller -> controller.setReservation(reservation));
                    Stage dialog = new Stage();
                    dialog.initOwner(reservationTable.getScene().getWindow());
                    dialog.initModality(Modality.WINDOW_MODAL);
                    dialog.setTitle("Détails de la réservation #" + reservation.getId());
                    dialog.setMinWidth(680);
                    dialog.setMinHeight(560);
                    dialog.setScene(new Scene(details));
                    dialog.showAndWait();
                    loadReservations(searchField.getText());
                } catch (IOException | RuntimeException exception) {
                    LOGGER.log(Level.SEVERE, "Impossible d'ouvrir les détails de réservation.", exception);
                    showStatus("Les détails de réservation n'ont pas pu être ouverts.", true);
                }
            }

            @Override
            protected void updateItem(Reservation reservation, boolean empty) {
                super.updateItem(reservation, empty);
                if (empty || reservation == null) {
                    setGraphic(null);
                    return;
                }
                boolean confirmed = reservation.getStatus() == ReservationStatus.CONFIRMED;
                editItem.setDisable(!confirmed);
                cancelItem.setDisable(!confirmed);
                setGraphic(actionsMenu);
            }
        });
    }

    private void openReservationForm(Reservation reservation) {
        try {
            Parent form = NavigationUtil.load(RESERVATION_FORM, ReservationFormController.class, controller -> {
                controller.setOnSaved(saved -> reloadReservations());
                controller.setReservation(reservation);
            });
            Stage dialog = new Stage();
            dialog.initOwner(reservationTable.getScene().getWindow());
            dialog.initModality(Modality.WINDOW_MODAL);
            dialog.setTitle(reservation == null ? "Nouvelle réservation" : "Modifier la réservation");
            dialog.setMinWidth(520);
            dialog.setMinHeight(560);
            dialog.setScene(new Scene(form));
            dialog.showAndWait();
        } catch (IOException | RuntimeException exception) {
            LOGGER.log(Level.SEVERE, "Impossible d'ouvrir le formulaire de réservation.", exception);
            showStatus("Le formulaire de réservation n'a pas pu être ouvert.", true);
        }
    }

    private void confirmCancellation(Reservation reservation) {
        if (reservation.getStatus() != ReservationStatus.CONFIRMED) {
            return;
        }
        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION,
                "Annuler la réservation #" + reservation.getId() + " pour "
                        + reservation.getClientName() + " ?",
                ButtonType.CANCEL, ButtonType.OK);
        confirmation.setTitle("Confirmer l'annulation");
        confirmation.setHeaderText("L'historique sera conservé et les places seront libérées.");
        Window owner = reservationTable.getScene().getWindow();
        confirmation.initOwner(owner);
        Optional<ButtonType> answer = confirmation.showAndWait();
        if (answer.isPresent() && answer.get() == ButtonType.OK) {
            runTask("Annulation de la réservation...", () -> {
                reservationService.cancelReservation(reservation.getId());
                return null;
            }, ignored -> loadReservations(searchField.getText()));
        }
    }

    private void reloadReservations() {
        searchField.clear();
        loadReservations("");
    }

    private void loadReservations(String query) {
        runTask("Chargement des réservations...", () -> reservationService.searchReservations(query),
                result -> {
                    reservations.setAll(result);
                    showStatus(result.size() + " réservation(s) trouvée(s).", false);
                });
    }

    private <T> void runTask(String progressMessage, TaskOperation<T> operation, TaskSuccess<T> onSuccess) {
        if (activeTask != null) {
            return;
        }
        setBusy(true);
        showStatus(progressMessage, false);
        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                return operation.run();
            }
        };
        activeTask = task;
        task.setOnSucceeded(event -> {
            activeTask = null;
            setBusy(false);
            onSuccess.accept(task.getValue());
        });
        task.setOnFailed(event -> {
            activeTask = null;
            setBusy(false);
            Throwable failure = task.getException();
            if (failure instanceof BusinessException) {
                showStatus(failure.getMessage(), true);
            } else if (failure instanceof DataAccessException) {
                LOGGER.log(Level.WARNING, "Erreur d'accès aux données du module réservations.", failure);
                showStatus("Impossible d'accéder aux données des réservations. Vérifiez la base de données.", true);
            } else {
                LOGGER.log(Level.SEVERE, "Erreur inattendue dans le module réservations.", failure);
                showStatus("Une erreur inattendue est survenue.", true);
            }
        });
        Thread thread = new Thread(task, "reservation-operation");
        thread.setDaemon(true);
        thread.start();
    }

    private void setBusy(boolean busy) {
        searchField.setDisable(busy);
        searchButton.setDisable(busy);
        refreshButton.setDisable(busy);
        addButton.setDisable(busy);
        reservationTable.setDisable(busy);
    }

    private void showStatus(String message, boolean error) {
        statusLabel.setText(message);
        statusLabel.setStyle(error ? "-fx-text-fill: #b42318;" : "-fx-text-fill: #53657d;");
    }

    @FunctionalInterface
    private interface TaskOperation<T> {
        T run() throws Exception;
    }

    @FunctionalInterface
    private interface TaskSuccess<T> {
        void accept(T value);
    }
}

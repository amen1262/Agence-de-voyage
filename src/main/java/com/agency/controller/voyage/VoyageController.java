package com.agency.controller.voyage;

import com.agency.exception.BusinessException;
import com.agency.exception.DataAccessException;
import com.agency.model.Voyage;
import com.agency.model.enums.VoyageStatus;
import com.agency.model.enums.Role;
import com.agency.security.SessionManager;
import com.agency.service.VoyageService;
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
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.HBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

public class VoyageController {

    private static final Logger LOGGER = Logger.getLogger(VoyageController.class.getName());
    private static final String VOYAGE_FORM = "/com/agency/view/voyages/voyage-form.fxml";
    private final VoyageService voyageService = new VoyageService();
    private final ObservableList<Voyage> voyages = FXCollections.observableArrayList();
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
    private TableView<Voyage> voyageTable;

    @FXML
    private TableColumn<Voyage, Integer> idColumn;

    @FXML
    private TableColumn<Voyage, String> destinationColumn;

    @FXML
    private TableColumn<Voyage, String> descriptionColumn;

    @FXML
    private TableColumn<Voyage, LocalDate> departureDateColumn;

    @FXML
    private TableColumn<Voyage, LocalDate> returnDateColumn;

    @FXML
    private TableColumn<Voyage, BigDecimal> priceColumn;

    @FXML
    private TableColumn<Voyage, Integer> capacityColumn;

    @FXML
    private TableColumn<Voyage, Integer> reservedColumn;

    @FXML
    private TableColumn<Voyage, Integer> availableColumn;

    @FXML
    private TableColumn<Voyage, VoyageStatus> statusColumn;

    @FXML
    private TableColumn<Voyage, Voyage> actionsColumn;

    @FXML
    private Label statusLabel;

    @FXML
    private void initialize() {
        voyageTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        idColumn.setCellValueFactory(new PropertyValueFactory<>("id"));
        destinationColumn.setCellValueFactory(new PropertyValueFactory<>("destination"));
        descriptionColumn.setCellValueFactory(new PropertyValueFactory<>("description"));
        departureDateColumn.setCellValueFactory(new PropertyValueFactory<>("departureDate"));
        returnDateColumn.setCellValueFactory(new PropertyValueFactory<>("returnDate"));
        priceColumn.setCellValueFactory(new PropertyValueFactory<>("price"));
        capacityColumn.setCellValueFactory(new PropertyValueFactory<>("totalCapacity"));
        reservedColumn.setCellValueFactory(new PropertyValueFactory<>("reservedPlaces"));
        availableColumn.setCellValueFactory(new PropertyValueFactory<>("availablePlaces"));
        statusColumn.setCellValueFactory(new PropertyValueFactory<>("status"));
        actionsColumn.setCellValueFactory(data -> new ReadOnlyObjectWrapper<>(data.getValue()));
        voyageTable.setItems(voyages);

        boolean admin = isAdmin();
        addButton.setVisible(admin);
        addButton.setManaged(admin);
        actionsColumn.setVisible(admin);
        configureActionsColumn();
        searchField.setOnAction(event -> searchVoyages());
        loadVoyages("");
    }

    @FXML
    private void searchVoyages() {
        loadVoyages(searchField.getText());
    }

    @FXML
    private void refreshVoyages() {
        searchField.clear();
        loadVoyages("");
    }

    @FXML
    private void addVoyage() {
        if (requireAdmin()) {
            openVoyageForm(null);
        }
    }

    private void configureActionsColumn() {
        actionsColumn.setCellFactory(column -> new TableCell<>() {
            private final Button editButton = new Button("Modifier");
            private final Button deleteButton = new Button("Supprimer");
            private final HBox buttons = new HBox(6, editButton, deleteButton);

            {
                editButton.setOnAction(event -> {
                    if (requireAdmin()) {
                        openVoyageForm(getTableView().getItems().get(getIndex()));
                    }
                });
                deleteButton.setOnAction(event -> {
                    if (requireAdmin()) {
                        confirmDelete(getTableView().getItems().get(getIndex()));
                    }
                });
            }

            @Override
            protected void updateItem(Voyage voyage, boolean empty) {
                super.updateItem(voyage, empty);
                setGraphic(empty || voyage == null ? null : buttons);
            }
        });
    }

    private void openVoyageForm(Voyage voyage) {
        if (!requireAdmin()) {
            return;
        }
        try {
            Parent form = NavigationUtil.load(VOYAGE_FORM, VoyageFormController.class, controller -> {
                controller.setVoyage(voyage);
                controller.setOnSaved(savedVoyage -> reloadAllVoyages());
            });
            Stage dialog = new Stage();
            dialog.initOwner(voyageTable.getScene().getWindow());
            dialog.initModality(Modality.WINDOW_MODAL);
            dialog.setTitle(voyage == null ? "Ajouter un voyage" : "Modifier un voyage");
            dialog.setMinWidth(520);
            dialog.setMinHeight(650);
            dialog.setScene(new Scene(form));
            dialog.showAndWait();
        } catch (IOException | RuntimeException exception) {
            LOGGER.log(Level.SEVERE, "Impossible d'ouvrir le formulaire voyage.", exception);
            showStatus("Le formulaire voyage n'a pas pu être ouvert.", true);
        }
    }

    private void confirmDelete(Voyage voyage) {
        if (!requireAdmin()) {
            return;
        }
        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION,
                "Supprimer le voyage vers " + voyage.getDestination() + " ?",
                ButtonType.CANCEL, ButtonType.OK);
        confirmation.setTitle("Confirmer la suppression");
        confirmation.setHeaderText("Un voyage avec un historique de réservations ne peut pas être supprimé.");
        Window owner = voyageTable.getScene().getWindow();
        confirmation.initOwner(owner);
        Optional<ButtonType> answer = confirmation.showAndWait();
        if (answer.isPresent() && answer.get() == ButtonType.OK) {
            runTask("Suppression du voyage...", () -> {
                voyageService.deleteVoyage(voyage.getId());
                return null;
            }, ignored -> loadVoyages(searchField.getText()));
        }
    }

    private void reloadAllVoyages() {
        searchField.clear();
        loadVoyages("");
    }

    private void loadVoyages(String query) {
        runTask("Chargement des voyages...", () -> voyageService.searchVoyages(query),
                result -> {
                    voyages.setAll(result);
                    showStatus(result.size() + " voyage(s) trouvé(s).", false);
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
                LOGGER.log(Level.WARNING, "Erreur d'accès aux données du module voyages.", failure);
                showStatus("Impossible d'accéder aux données des voyages. Vérifiez la base de données.", true);
            } else {
                LOGGER.log(Level.SEVERE, "Erreur inattendue dans le module voyages.", failure);
                showStatus("Une erreur inattendue est survenue.", true);
            }
        });

        Thread thread = new Thread(task, "voyage-operation");
        thread.setDaemon(true);
        thread.start();
    }

    private void setBusy(boolean busy) {
        searchField.setDisable(busy);
        searchButton.setDisable(busy);
        refreshButton.setDisable(busy);
        addButton.setDisable(busy);
        voyageTable.setDisable(busy);
    }

    private void showStatus(String message, boolean error) {
        statusLabel.setText(message);
        statusLabel.setStyle(error ? "-fx-text-fill: #b42318;" : "-fx-text-fill: #53657d;");
    }

    private boolean isAdmin() {
        return SessionManager.getCurrentUser() != null
                && SessionManager.getCurrentUser().getRole() == Role.ADMIN;
    }

    private boolean requireAdmin() {
        if (isAdmin()) {
            return true;
        }
        showStatus("Seuls les administrateurs peuvent gérer les voyages.", true);
        return false;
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

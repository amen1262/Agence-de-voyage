package com.agency.controller.client;

import com.agency.exception.BusinessException;
import com.agency.exception.DataAccessException;
import com.agency.model.Client;
import com.agency.service.ClientService;
import com.agency.util.NavigationUtil;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.Parent;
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
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

public class ClientController {

    private static final Logger LOGGER = Logger.getLogger(ClientController.class.getName());
    private static final String CLIENT_FORM = "/com/agency/view/clients/client-form.fxml";
    private static final String CLIENT_HISTORY = "/com/agency/view/clients/client-history.fxml";

    private final ClientService clientService = new ClientService();
    private final ObservableList<Client> clients = FXCollections.observableArrayList();

    @FXML
    private TextField searchField;

    @FXML
    private Button searchButton;

    @FXML
    private Button refreshButton;

    @FXML
    private Button addButton;

    @FXML
    private TableView<Client> clientTable;

    @FXML
    private TableColumn<Client, Integer> idColumn;

    @FXML
    private TableColumn<Client, String> lastNameColumn;

    @FXML
    private TableColumn<Client, String> firstNameColumn;

    @FXML
    private TableColumn<Client, String> emailColumn;

    @FXML
    private TableColumn<Client, String> phoneColumn;

    @FXML
    private TableColumn<Client, String> addressColumn;

    @FXML
    private TableColumn<Client, Client> actionsColumn;

    @FXML
    private Label statusLabel;

    @FXML
    private void initialize() {
        clientTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        idColumn.setCellValueFactory(new PropertyValueFactory<>("id"));
        lastNameColumn.setCellValueFactory(new PropertyValueFactory<>("lastName"));
        firstNameColumn.setCellValueFactory(new PropertyValueFactory<>("firstName"));
        emailColumn.setCellValueFactory(new PropertyValueFactory<>("email"));
        phoneColumn.setCellValueFactory(new PropertyValueFactory<>("phone"));
        addressColumn.setCellValueFactory(new PropertyValueFactory<>("address"));
        actionsColumn.setCellValueFactory(data -> new ReadOnlyObjectWrapper<>(data.getValue()));
        clientTable.setItems(clients);
        configureActionsColumn();
        searchField.setOnAction(event -> searchClients());
        loadClients("");
    }

    @FXML
    private void searchClients() {
        loadClients(searchField.getText());
    }

    @FXML
    private void refreshClients() {
        searchField.clear();
        loadClients("");
    }

    @FXML
    private void addClient() {
        openClientForm(null);
    }

    private void configureActionsColumn() {
        actionsColumn.setCellFactory(column -> new TableCell<>() {
            private final Button historyButton = new Button("Historique");
            private final Button editButton = new Button("Modifier");
            private final Button deleteButton = new Button("Supprimer");
            private final HBox buttons = new HBox(6, historyButton, editButton, deleteButton);

            {
                historyButton.setOnAction(event ->
                        openClientHistory(getTableView().getItems().get(getIndex())));
                editButton.setOnAction(event -> openClientForm(getTableView().getItems().get(getIndex())));
                deleteButton.setOnAction(event -> confirmDelete(getTableView().getItems().get(getIndex())));
            }

            @Override
            protected void updateItem(Client client, boolean empty) {
                super.updateItem(client, empty);
                setGraphic(empty || client == null ? null : buttons);
            }
        });
    }

    private void openClientHistory(Client client) {
        try {
            Parent history = NavigationUtil.load(CLIENT_HISTORY, ClientHistoryController.class,
                    controller -> controller.setClient(client));
            Stage dialog = new Stage();
            dialog.initOwner(clientTable.getScene().getWindow());
            dialog.initModality(Modality.WINDOW_MODAL);
            dialog.setTitle("Historique des réservations — "
                    + client.getFirstName() + " " + client.getLastName());
            dialog.setMinWidth(980);
            dialog.setMinHeight(560);
            dialog.setScene(new javafx.scene.Scene(history));
            dialog.showAndWait();
        } catch (IOException | RuntimeException exception) {
            LOGGER.log(Level.SEVERE, "Impossible d'ouvrir l'historique des réservations du client.", exception);
            showStatus("L'historique des réservations n'a pas pu être ouvert.", true);
        }
    }

    private void openClientForm(Client client) {
        try {
            Parent form = NavigationUtil.load(CLIENT_FORM, ClientFormController.class, controller -> {
                controller.setClient(client);
                controller.setOnSaved(savedClient -> reloadAllClients());
            });
            Stage dialog = new Stage();
            dialog.initOwner(clientTable.getScene().getWindow());
            dialog.initModality(Modality.WINDOW_MODAL);
            dialog.setTitle(client == null ? "Ajouter un client" : "Modifier un client");
            dialog.setMinWidth(480);
            dialog.setMinHeight(520);
            dialog.setScene(new javafx.scene.Scene(form));
            dialog.showAndWait();
        } catch (IOException | RuntimeException exception) {
            LOGGER.log(Level.SEVERE, "Impossible d'ouvrir le formulaire client.", exception);
            showStatus("Le formulaire client n'a pas pu être ouvert.", true);
        }
    }

    private void confirmDelete(Client client) {
        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION,
                "Supprimer le client " + client.getFirstName() + " " + client.getLastName() + " ?",
                ButtonType.CANCEL, ButtonType.OK);
        confirmation.setTitle("Confirmer la suppression");
        confirmation.setHeaderText("Cette action est irréversible.");
        Window owner = clientTable.getScene().getWindow();
        confirmation.initOwner(owner);
        Optional<ButtonType> answer = confirmation.showAndWait();
        if (answer.isPresent() && answer.get() == ButtonType.OK) {
            runTask("Suppression du client...", () -> {
                clientService.deleteClient(client.getId());
                return null;
            }, ignored -> loadClients(searchField.getText()));
        }
    }

    private void reloadAllClients() {
        searchField.clear();
        loadClients("");
    }

    private void loadClients(String query) {
        runTask("Chargement des clients...", () -> clientService.searchClients(query),
                result -> {
                    clients.setAll(result);
                    showStatus(result.size() + " client(s) trouvé(s).", false);
                });
    }

    private <T> void runTask(String progressMessage, TaskOperation<T> operation, TaskSuccess<T> onSuccess) {
        setBusy(true);
        showStatus(progressMessage, false);

        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                return operation.run();
            }
        };
        task.setOnSucceeded(event -> {
            setBusy(false);
            onSuccess.accept(task.getValue());
        });
        task.setOnFailed(event -> {
            setBusy(false);
            Throwable failure = task.getException();
            if (failure instanceof BusinessException) {
                showStatus(failure.getMessage(), true);
            } else if (failure instanceof DataAccessException) {
                LOGGER.log(Level.WARNING, "Erreur d'accès aux données du module clients.", failure);
                showStatus("Impossible d'accéder aux données des clients. Vérifiez la base de données.", true);
            } else {
                LOGGER.log(Level.SEVERE, "Erreur inattendue dans le module clients.", failure);
                showStatus("Une erreur inattendue est survenue.", true);
            }
        });

        Thread thread = new Thread(task, "client-operation");
        thread.setDaemon(true);
        thread.start();
    }

    private void setBusy(boolean busy) {
        searchButton.setDisable(busy);
        refreshButton.setDisable(busy);
        addButton.setDisable(busy);
        clientTable.setDisable(busy);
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

package com.agency.controller.dashboard;

import com.agency.exception.BusinessException;
import com.agency.exception.DataAccessException;
import com.agency.model.User;
import com.agency.service.UserService;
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
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

public class UserController {

    private static final Logger LOGGER = Logger.getLogger(UserController.class.getName());
    private static final String USER_FORM = "/com/agency/view/users/user-form.fxml";
    private final UserService userService = new UserService();
    private final ObservableList<User> agents = FXCollections.observableArrayList();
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
    private TableView<User> userTable;

    @FXML
    private TableColumn<User, Integer> idColumn;

    @FXML
    private TableColumn<User, String> usernameColumn;

    @FXML
    private TableColumn<User, String> statusColumn;

    @FXML
    private TableColumn<User, User> actionsColumn;

    @FXML
    private Label statusLabel;

    @FXML
    private void initialize() {
        userTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        idColumn.setCellValueFactory(new PropertyValueFactory<>("id"));
        usernameColumn.setCellValueFactory(new PropertyValueFactory<>("username"));
        statusColumn.setCellValueFactory(data ->
                new ReadOnlyObjectWrapper<>(data.getValue().isActive() ? "Actif" : "Désactivé"));
        actionsColumn.setCellValueFactory(data -> new ReadOnlyObjectWrapper<>(data.getValue()));
        userTable.setItems(agents);
        configureActionsColumn();
        searchField.setOnAction(event -> searchAgents());
        loadAgents("");
    }

    @FXML
    private void searchAgents() {
        loadAgents(searchField.getText());
    }

    @FXML
    private void refreshAgents() {
        searchField.clear();
        loadAgents("");
    }

    @FXML
    private void addAgent() {
        openUserForm(null);
    }

    private void configureActionsColumn() {
        actionsColumn.setCellFactory(column -> new TableCell<>() {
            private final Button editButton = new Button("Modifier");
            private final Button statusButton = new Button();
            private final HBox buttons = new HBox(6, editButton, statusButton);

            {
                editButton.setOnAction(event -> openUserForm(getTableView().getItems().get(getIndex())));
                statusButton.setOnAction(event -> confirmStatusChange(getTableView().getItems().get(getIndex())));
            }

            @Override
            protected void updateItem(User agent, boolean empty) {
                super.updateItem(agent, empty);
                if (empty || agent == null) {
                    setGraphic(null);
                    return;
                }
                statusButton.setText(agent.isActive() ? "Désactiver" : "Activer");
                setGraphic(buttons);
            }
        });
    }

    private void openUserForm(User agent) {
        try {
            Parent form = NavigationUtil.load(USER_FORM, UserFormController.class, controller -> {
                controller.setAgent(agent);
                controller.setOnSaved(saved -> loadAgents(searchField.getText()));
            });
            Stage dialog = new Stage();
            dialog.initOwner(userTable.getScene().getWindow());
            dialog.initModality(Modality.WINDOW_MODAL);
            dialog.setTitle(agent == null ? "Créer un compte agent" : "Modifier un compte agent");
            dialog.setMinWidth(460);
            dialog.setMinHeight(440);
            dialog.setScene(new Scene(form));
            dialog.showAndWait();
        } catch (IOException | RuntimeException exception) {
            LOGGER.log(Level.SEVERE, "Impossible d'ouvrir le formulaire de compte agent.", exception);
            showStatus("Le formulaire de compte agent n'a pas pu être ouvert.", true);
        }
    }

    private void confirmStatusChange(User agent) {
        boolean activate = !agent.isActive();
        String action = activate ? "activer" : "désactiver";
        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION,
                "Voulez-vous " + action + " le compte « " + agent.getUsername() + " » ?",
                ButtonType.CANCEL, ButtonType.OK);
        confirmation.setTitle("Confirmer le changement de statut");
        confirmation.setHeaderText(activate
                ? "L'agent pourra de nouveau se connecter."
                : "L'agent ne pourra plus se connecter. Son historique sera conservé.");
        Window owner = userTable.getScene().getWindow();
        confirmation.initOwner(owner);
        Optional<ButtonType> answer = confirmation.showAndWait();
        if (answer.isPresent() && answer.get() == ButtonType.OK) {
            runTask(activate ? "Activation du compte..." : "Désactivation du compte...",
                    () -> {
                        userService.setAgentActive(agent.getId(), activate);
                        return null;
                    },
                    ignored -> loadAgents(searchField.getText()));
        }
    }

    private void loadAgents(String query) {
        runTask("Chargement des comptes agents...", () -> userService.findAgents(query), result -> {
            agents.setAll(result);
            showStatus(result.size() + " compte(s) agent trouvé(s).", false);
        });
    }

    private <T> void runTask(String message, TaskOperation<T> operation, TaskSuccess<T> onSuccess) {
        if (activeTask != null) {
            return;
        }
        setBusy(true);
        showStatus(message, false);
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
                LOGGER.log(Level.WARNING, "Erreur d'accès aux données des comptes agents.", failure);
                showStatus("Impossible d'accéder aux comptes agents. Vérifiez la base de données.", true);
            } else {
                LOGGER.log(Level.SEVERE, "Erreur inattendue dans le module des comptes agents.", failure);
                showStatus("Une erreur inattendue est survenue.", true);
            }
        });
        Thread thread = new Thread(task, "agent-account-operation");
        thread.setDaemon(true);
        thread.start();
    }

    private void setBusy(boolean busy) {
        searchField.setDisable(busy);
        searchButton.setDisable(busy);
        refreshButton.setDisable(busy);
        addButton.setDisable(busy);
        userTable.setDisable(busy);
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

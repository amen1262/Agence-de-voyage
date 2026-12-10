package com.agency.controller.dashboard;

import com.agency.exception.BusinessException;
import com.agency.exception.DataAccessException;
import com.agency.exception.ValidationException;
import com.agency.model.User;
import com.agency.service.UserService;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.stage.Stage;

import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

public class UserFormController {

    private static final Logger LOGGER = Logger.getLogger(UserFormController.class.getName());
    private final UserService userService = new UserService();
    private User agent;
    private Consumer<User> onSaved = saved -> { };
    private boolean saving;

    @FXML
    private TextField usernameField;

    @FXML
    private PasswordField passwordField;

    @FXML
    private PasswordField confirmPasswordField;

    @FXML
    private Label passwordHintLabel;

    @FXML
    private Label errorLabel;

    @FXML
    private Button saveButton;

    public void setAgent(User agent) {
        this.agent = agent;
        if (agent != null) {
            usernameField.setText(agent.getUsername());
            passwordHintLabel.setText("Laissez les mots de passe vides pour conserver le mot de passe actuel.");
        }
    }

    public void setOnSaved(Consumer<User> onSaved) {
        this.onSaved = Objects.requireNonNull(onSaved, "onSaved");
    }

    @FXML
    private void saveAgent() {
        errorLabel.setText("");
        if (saving) {
            return;
        }
        String username;
        String password;
        try {
            username = readUsername();
            password = readPassword();
        } catch (ValidationException exception) {
            errorLabel.setText(exception.getMessage());
            return;
        }

        saving = true;
        setBusy(true);
        Task<User> task = new Task<>() {
            @Override
            protected User call() {
                if (agent == null) {
                    return userService.createAgent(username, password);
                }
                userService.updateAgent(agent.getId(), username, password.isEmpty() ? null : password);
                return new User(agent.getId(), username, "", agent.getRole(), agent.getStatus());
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
                LOGGER.log(Level.WARNING, "Erreur d'accès aux données lors de l'enregistrement du compte.", failure);
                errorLabel.setText("Impossible d'enregistrer le compte agent. Vérifiez les données saisies.");
            } else {
                LOGGER.log(Level.SEVERE, "Erreur inattendue lors de l'enregistrement du compte agent.", failure);
                errorLabel.setText("Une erreur inattendue est survenue.");
            }
        });
        Thread thread = new Thread(task, "agent-account-save");
        thread.setDaemon(true);
        thread.start();
    }

    @FXML
    private void cancel() {
        close();
    }

    private String readUsername() {
        String username = usernameField.getText() == null ? "" : usernameField.getText().trim();
        if (username.isEmpty()) {
            throw new ValidationException("Le nom d'utilisateur est obligatoire.");
        }
        if (username.length() < 3 || username.length() > 50) {
            throw new ValidationException("Le nom d'utilisateur doit contenir entre 3 et 50 caractères.");
        }
        if (!username.matches("[A-Za-z0-9._-]+")) {
            throw new ValidationException(
                    "Utilisez uniquement des lettres non accentuées, chiffres, point, tiret ou souligné.");
        }
        return username;
    }

    private String readPassword() {
        String password = passwordField.getText() == null ? "" : passwordField.getText();
        String confirmation = confirmPasswordField.getText() == null ? "" : confirmPasswordField.getText();
        if (agent == null && password.isEmpty()) {
            throw new ValidationException("Le mot de passe est obligatoire pour créer un compte.");
        }
        if (!password.equals(confirmation)) {
            throw new ValidationException("Les deux mots de passe ne correspondent pas.");
        }
        if (!password.isEmpty() && (password.isBlank() || password.length() < 8
                || password.getBytes(StandardCharsets.UTF_8).length > 72)) {
            throw new ValidationException("Le mot de passe doit contenir entre 8 et 72 caractères.");
        }
        return password;
    }

    private void setBusy(boolean busy) {
        usernameField.setDisable(busy);
        passwordField.setDisable(busy);
        confirmPasswordField.setDisable(busy);
        saveButton.setDisable(busy);
    }

    private void close() {
        ((Stage) saveButton.getScene().getWindow()).close();
    }
}

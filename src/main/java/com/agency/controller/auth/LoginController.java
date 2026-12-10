package com.agency.controller.auth;

import com.agency.exception.BusinessException;
import com.agency.exception.DataAccessException;
import com.agency.model.User;
import com.agency.service.AuthService;
import com.agency.util.NavigationUtil;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.stage.Stage;

import java.io.IOException;
import java.util.logging.Level;
import java.util.logging.Logger;

public class LoginController {

    private static final Logger LOGGER = Logger.getLogger(LoginController.class.getName());

    private final AuthService authService = new AuthService();

    @FXML
    private TextField usernameField;

    @FXML
    private PasswordField passwordField;

    @FXML
    private Button loginButton;

    @FXML
    private Label errorLabel;

    @FXML
    private void handleLogin() {
        String username = usernameField.getText() == null ? "" : usernameField.getText().trim();
        String password = passwordField.getText();
        errorLabel.setText("");
        if (username.isEmpty() || password == null || password.isEmpty()) {
            showError("Le nom d'utilisateur et le mot de passe sont obligatoires.");
            return;
        }
        loginButton.setDisable(true);

        Task<User> loginTask = new Task<>() {
            @Override
            protected User call() {
                return authService.login(username, password);
            }
        };

        loginTask.setOnSucceeded(event -> {
            try {
                showDashboard();
            } catch (IOException | RuntimeException exception) {
                authService.logout();
                LOGGER.log(Level.SEVERE, "Impossible de charger le tableau de bord.", exception);
                showError("Connexion réussie, mais l'espace de travail n'a pas pu être ouvert.");
                loginButton.setDisable(false);
            }
        });
        loginTask.setOnFailed(event -> {
            showLoginError(loginTask.getException());
            loginButton.setDisable(false);
            passwordField.clear();
            passwordField.requestFocus();
        });

        Thread thread = new Thread(loginTask, "agency-login");
        thread.setDaemon(true);
        thread.start();
    }

    private void showLoginError(Throwable failure) {
        if (failure instanceof BusinessException) {
            showError(failure.getMessage());
        } else if (failure instanceof DataAccessException) {
            showError("Connexion à la base de données impossible. Vérifiez le serveur et sa configuration.");
            LOGGER.log(Level.WARNING, "Échec de l'accès à la base lors de la connexion.", failure);
        } else {
            showError("Une erreur inattendue est survenue pendant la connexion.");
            LOGGER.log(Level.SEVERE, "Erreur inattendue pendant la connexion.", failure);
        }
    }

    private void showDashboard() throws IOException {
        Parent dashboard = NavigationUtil.load("/com/agency/view/layout/dashboard.fxml");

        Stage stage = (Stage) loginButton.getScene().getWindow();
        stage.setScene(new Scene(dashboard, 1100, 700));
        stage.setMinWidth(800);
        stage.setMinHeight(550);
    }

    private void showError(String message) {
        errorLabel.setText(message);
    }
}

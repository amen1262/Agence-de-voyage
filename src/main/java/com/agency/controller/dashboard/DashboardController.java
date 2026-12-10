package com.agency.controller.dashboard;

import com.agency.model.User;
import com.agency.model.enums.Role;
import com.agency.security.SessionManager;
import com.agency.util.NavigationUtil;
import com.agency.controller.dashboard.HomeController.DashboardAction;
import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import java.io.IOException;
import java.util.logging.Level;
import java.util.logging.Logger;

public class DashboardController {

    private static final Logger LOGGER = Logger.getLogger(DashboardController.class.getName());
    private static final String HOME_PAGE = "/com/agency/view/dashboard/home.fxml";

    @FXML
    private Label welcomeLabel;

    @FXML
    private Label roleLabel;

    @FXML
    private StackPane contentArea;

    @FXML
    private Button statisticsButton;

    @FXML
    private Button usersButton;

    @FXML
    private void initialize() {
        User user = SessionManager.getCurrentUser();
        if (user == null) {
            welcomeLabel.setText("Aucun utilisateur connecté");
            roleLabel.setText("");
            statisticsButton.setVisible(false);
            statisticsButton.setManaged(false);
            usersButton.setVisible(false);
            usersButton.setManaged(false);
        } else {
            welcomeLabel.setText(user.getUsername());
            roleLabel.setText(user.getRole() == Role.ADMIN ? "Administrateur" : "Agent");
            boolean isAdmin = user.getRole() == Role.ADMIN;
            statisticsButton.setVisible(isAdmin);
            statisticsButton.setManaged(isAdmin);
            usersButton.setVisible(isAdmin);
            usersButton.setManaged(isAdmin);
        }

        showDashboard();
    }

    @FXML
    private void showDashboard() {
        try {
            NavigationUtil.navigate(contentArea, HOME_PAGE, HomeController.class,
                    controller -> {
                        controller.setOnNavigate(this::navigateFromHome);
                        User user = SessionManager.getCurrentUser();
                        controller.setUsername(user == null ? null : user.getUsername());
                    });
        } catch (IOException | RuntimeException exception) {
            LOGGER.log(Level.SEVERE, "Impossible de charger le tableau de bord.", exception);
            contentArea.getChildren().setAll(new Label("Impossible de charger le tableau de bord."));
        }
    }

    @FXML
    private void showClients() {
        try {
            NavigationUtil.navigate(contentArea, "/com/agency/view/clients/client-list.fxml");
        } catch (IOException | RuntimeException exception) {
            LOGGER.log(Level.SEVERE, "Impossible de charger la gestion des clients.", exception);
            contentArea.getChildren().setAll(new Label("Impossible de charger la gestion des clients."));
        }
    }

    @FXML
    private void showVoyages() {
        try {
            NavigationUtil.navigate(contentArea, "/com/agency/view/voyages/voyage-list.fxml");
        } catch (IOException | RuntimeException exception) {
            LOGGER.log(Level.SEVERE, "Impossible de charger la gestion des voyages.", exception);
            contentArea.getChildren().setAll(new Label("Impossible de charger la gestion des voyages."));
        }
    }

    @FXML
    private void showReservations() {
        try {
            NavigationUtil.navigate(contentArea, "/com/agency/view/reservations/reservation-list.fxml");
        } catch (IOException | RuntimeException exception) {
            LOGGER.log(Level.SEVERE, "Impossible de charger la gestion des réservations.", exception);
            contentArea.getChildren().setAll(new Label("Impossible de charger la gestion des réservations."));
        }
    }

    @FXML
    private void showStatistics() {
        if (isAdmin()) {
            try {
                NavigationUtil.navigate(contentArea, "/com/agency/view/dashboard/statistics.fxml");
            } catch (IOException | RuntimeException exception) {
                LOGGER.log(Level.SEVERE, "Impossible de charger les statistiques.", exception);
                contentArea.getChildren().setAll(new Label("Impossible de charger les statistiques."));
            }
        }
    }

    @FXML
    private void showUsers() {
        if (isAdmin()) {
            try {
                NavigationUtil.navigate(contentArea, "/com/agency/view/users/user-list.fxml");
            } catch (IOException | RuntimeException exception) {
                LOGGER.log(Level.SEVERE, "Impossible de charger la gestion des comptes agents.", exception);
                contentArea.getChildren().setAll(new Label("Impossible de charger les comptes agents."));
            }
        }
    }

    @FXML
    private void handleLogout() {
        SessionManager.logout();
        try {
            Parent login = NavigationUtil.load("/com/agency/view/auth/login.fxml");
            Stage stage = (Stage) contentArea.getScene().getWindow();
            stage.setScene(new Scene(login, 900, 600));
            stage.setMinWidth(600);
            stage.setMinHeight(450);
        } catch (IOException | RuntimeException exception) {
            LOGGER.log(Level.SEVERE, "Impossible de revenir à l'écran de connexion.", exception);
            contentArea.getChildren().setAll(new Label(
                    "Déconnexion effectuée, mais l'écran de connexion n'a pas pu être ouvert."));
        }
    }

    private boolean isAdmin() {
        User user = SessionManager.getCurrentUser();
        return user != null && user.getRole() == Role.ADMIN;
    }

    private void navigateFromHome(DashboardAction action) {
        switch (action) {
            case CLIENTS -> showClients();
            case VOYAGES -> showVoyages();
            case RESERVATIONS -> showReservations();
        }
    }
}

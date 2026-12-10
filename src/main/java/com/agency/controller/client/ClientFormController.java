package com.agency.controller.client;

import com.agency.exception.BusinessException;
import com.agency.exception.DataAccessException;
import com.agency.exception.ValidationException;
import com.agency.model.Client;
import com.agency.service.ClientService;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.stage.Stage;

import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

public class ClientFormController {

    private static final Logger LOGGER = Logger.getLogger(ClientFormController.class.getName());
    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[A-Z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Z0-9](?:[A-Z0-9-]{0,61}[A-Z0-9])?"
                    + "(?:\\.[A-Z0-9](?:[A-Z0-9-]{0,61}[A-Z0-9])?)+$",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern PHONE_PATTERN = Pattern.compile("^[+0-9().\\s-]{7,30}$");

    private final ClientService clientService = new ClientService();
    private Client client;
    private Consumer<Client> onSaved = savedClient -> { };

    @FXML
    private TextField lastNameField;

    @FXML
    private TextField firstNameField;

    @FXML
    private TextField emailField;

    @FXML
    private TextField phoneField;

    @FXML
    private TextField addressField;

    @FXML
    private Button saveButton;

    @FXML
    private Label errorLabel;

    public void setClient(Client client) {
        this.client = client;
        if (client != null) {
            lastNameField.setText(client.getLastName());
            firstNameField.setText(client.getFirstName());
            emailField.setText(client.getEmail());
            phoneField.setText(client.getPhone());
            addressField.setText(client.getAddress());
        }
    }

    public void setOnSaved(Consumer<Client> onSaved) {
        this.onSaved = Objects.requireNonNull(onSaved, "onSaved");
    }

    @FXML
    private void saveClient() {
        errorLabel.setText("");
        Client formClient;
        try {
            formClient = readAndValidateForm();
        } catch (ValidationException exception) {
            showError(exception.getMessage());
            return;
        }

        saveButton.setDisable(true);
        Task<Client> task = new Task<>() {
            @Override
            protected Client call() {
                if (client == null) {
                    return clientService.createClient(formClient);
                }
                clientService.updateClient(formClient);
                return formClient;
            }
        };
        task.setOnSucceeded(event -> {
            onSaved.accept(task.getValue());
            close();
        });
        task.setOnFailed(event -> {
            saveButton.setDisable(false);
            Throwable failure = task.getException();
            if (failure instanceof BusinessException) {
                showError(failure.getMessage());
            } else if (failure instanceof DataAccessException) {
                LOGGER.log(Level.WARNING, "Erreur d'accès aux données lors de l'enregistrement du client.", failure);
                showError("Impossible d'enregistrer le client. Vérifiez les données et la connexion à la base.");
            } else {
                LOGGER.log(Level.SEVERE, "Erreur inattendue lors de l'enregistrement du client.", failure);
                showError("Une erreur inattendue est survenue lors de l'enregistrement.");
            }
        });

        Thread thread = new Thread(task, "client-save");
        thread.setDaemon(true);
        thread.start();
    }

    @FXML
    private void cancel() {
        close();
    }

    private Client readAndValidateForm() {
        String lastName = required(lastNameField.getText(), "Le nom est obligatoire.", 80, "Le nom");
        String firstName = required(firstNameField.getText(), "Le prénom est obligatoire.", 80, "Le prénom");
        String email = required(emailField.getText(), "L'adresse email est obligatoire.", 120, "L'adresse email")
                .toLowerCase(Locale.ROOT);
        String phone = required(phoneField.getText(), "Le numéro de téléphone est obligatoire.",
                30, "Le numéro de téléphone");
        String address = optional(addressField.getText(), 255, "L'adresse");

        if (!EMAIL_PATTERN.matcher(email).matches()) {
            throw new ValidationException("L'adresse email n'est pas valide.");
        }
        if (!PHONE_PATTERN.matcher(phone).matches()) {
            throw new ValidationException("Le numéro de téléphone n'est pas valide.");
        }

        int id = client == null ? 0 : client.getId();
        return new Client(id, lastName, firstName, email, phone, address);
    }

    private String required(String value, String emptyMessage, int maxLength, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(emptyMessage);
        }
        String normalized = value.trim();
        if (normalized.length() > maxLength) {
            throw new ValidationException(fieldName + " ne peut pas dépasser " + maxLength + " caractères.");
        }
        return normalized;
    }

    private String optional(String value, int maxLength, String fieldName) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim();
        if (normalized.length() > maxLength) {
            throw new ValidationException(fieldName + " ne peut pas dépasser " + maxLength + " caractères.");
        }
        return normalized;
    }

    private void showError(String message) {
        errorLabel.setText(message);
    }

    private void close() {
        Stage stage = (Stage) saveButton.getScene().getWindow();
        stage.close();
    }
}

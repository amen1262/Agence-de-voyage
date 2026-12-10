package com.agency.service;

import com.agency.dao.ClientDAO;
import com.agency.dao.ReservationDAO;
import com.agency.exception.BusinessException;
import com.agency.exception.DataAccessException;
import com.agency.model.Client;
import com.agency.model.Reservation;
import com.agency.security.SessionManager;

import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

public class ClientService {

    private final ClientDAO clientDAO;
    private final ReservationDAO reservationDAO;

    public ClientService() {
        this(new ClientDAO(), new ReservationDAO());
    }

    public ClientService(ClientDAO clientDAO) {
        this(clientDAO, new ReservationDAO());
    }

    public ClientService(ClientDAO clientDAO, ReservationDAO reservationDAO) {
        this.clientDAO = Objects.requireNonNull(clientDAO, "clientDAO");
        this.reservationDAO = Objects.requireNonNull(reservationDAO, "reservationDAO");
    }

    public List<Client> findAllClients() {
        requireAuthenticatedUser();
        return clientDAO.findAll();
    }

    public List<Client> searchClients(String query) {
        requireAuthenticatedUser();
        String normalizedQuery = query == null ? "" : query.trim();
        return normalizedQuery.isEmpty() ? clientDAO.findAll() : clientDAO.search(normalizedQuery);
    }

    public Optional<Client> findClientById(int id) {
        requireAuthenticatedUser();
        validateId(id);
        return clientDAO.findById(id);
    }

    public List<Reservation> findReservationHistory(int clientId) {
        requireAuthenticatedUser();
        validateId(clientId);
        if (!clientDAO.existsById(clientId)) {
            throw new BusinessException("Client introuvable.");
        }
        return reservationDAO.findByClientId(clientId);
    }

    public Client createClient(Client client) {
        requireAuthenticatedUser();
        Client normalizedClient = normalizeClient(Objects.requireNonNull(client, "client"));
        ensureEmailAvailable(normalizedClient.getEmail(), 0);

        try {
            int id = clientDAO.insert(normalizedClient);
            return new Client(id, normalizedClient.getLastName(), normalizedClient.getFirstName(),
                    normalizedClient.getEmail(), normalizedClient.getPhone(), normalizedClient.getAddress());
        } catch (DataAccessException exception) {
            if (isDuplicateKeyViolation(exception)) {
                throw new BusinessException("Cette adresse email est déjà utilisée par un autre client.");
            }
            throw exception;
        }
    }

    public void updateClient(Client client) {
        requireAuthenticatedUser();
        Objects.requireNonNull(client, "client");
        validateId(client.getId());
        Client normalizedClient = normalizeClient(client);
        ensureEmailAvailable(normalizedClient.getEmail(), normalizedClient.getId());

        try {
            boolean updated = clientDAO.update(normalizedClient);
            if (!updated && !clientDAO.existsById(normalizedClient.getId())) {
                throw new BusinessException("Client introuvable.");
            }
        } catch (DataAccessException exception) {
            if (isDuplicateKeyViolation(exception)) {
                throw new BusinessException("Cette adresse email est déjà utilisée par un autre client.");
            }
            throw exception;
        }
    }

    public void deleteClient(int id) {
        requireAuthenticatedUser();
        validateId(id);
        try {
            if (!clientDAO.delete(id)) {
                throw new BusinessException("Client introuvable.");
            }
        } catch (DataAccessException exception) {
            if (isForeignKeyViolation(exception)) {
                throw new BusinessException(
                        "Ce client ne peut pas être supprimé car il possède un historique de réservations.");
            }
            throw exception;
        }
    }

    private Client normalizeClient(Client client) {
        String lastName = trimToNull(client.getLastName());
        String firstName = trimToNull(client.getFirstName());
        String email = normalizeEmail(client.getEmail());
        String phone = trimToNull(client.getPhone());
        String address = client.getAddress() == null ? null : client.getAddress().trim();
        if (address != null && address.isEmpty()) {
            address = null;
        }

        return new Client(client.getId(), lastName, firstName, email, phone, address);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim();
        return normalized.isEmpty() ? null : normalized;
    }

    private String normalizeEmail(String email) {
        String normalized = trimToNull(email);
        return normalized == null ? null : normalized.toLowerCase(Locale.ROOT);
    }

    private void ensureEmailAvailable(String email, int excludedClientId) {
        if (clientDAO.existsByEmail(email, excludedClientId)) {
            throw new BusinessException("Cette adresse email est déjà utilisée par un autre client.");
        }
    }

    private void requireAuthenticatedUser() {
        if (!SessionManager.isLoggedIn()) {
            throw new BusinessException("Vous devez être connecté pour gérer les clients.");
        }
    }

    private void validateId(int id) {
        if (id <= 0) {
            throw new IllegalArgumentException("L'identifiant du client doit être positif.");
        }
    }

    private boolean isDuplicateKeyViolation(DataAccessException exception) {
        return hasMySqlErrorCode(exception, 1062);
    }

    private boolean isForeignKeyViolation(DataAccessException exception) {
        return hasMySqlErrorCode(exception, 1451);
    }

    private boolean hasMySqlErrorCode(DataAccessException exception, int errorCode) {
        Throwable cause = exception;
        while (cause != null) {
            if (cause instanceof SQLException sqlException && sqlException.getErrorCode() == errorCode) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }
}

package com.agency.service;

import com.agency.dao.UserDAO;
import com.agency.exception.BusinessException;
import com.agency.exception.DataAccessException;
import com.agency.model.User;
import com.agency.model.enums.Role;
import com.agency.security.PasswordHasher;
import com.agency.security.SessionManager;

import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;

public class UserService {

    private static final int MIN_PASSWORD_LENGTH = 8;
    private final UserDAO userDAO;

    public UserService() {
        this(new UserDAO());
    }

    public UserService(UserDAO userDAO) {
        this.userDAO = Objects.requireNonNull(userDAO, "userDAO");
    }

    public List<User> findAgents(String query) {
        requireAdmin();
        String normalized = query == null ? "" : query.trim();
        return normalized.isEmpty() ? userDAO.findAgents() : userDAO.searchAgents(normalized);
    }

    public User createAgent(String username, String password) {
        requireAdmin();
        String normalizedUsername = normalizeUsername(username);
        validatePassword(password);
        try {
            return userDAO.insertAgent(normalizedUsername, PasswordHasher.hash(password));
        } catch (DataAccessException exception) {
            if (hasMySqlErrorCode(exception, 1062)) {
                throw new BusinessException("Ce nom d'utilisateur est déjà utilisé.");
            }
            throw exception;
        }
    }

    public void updateAgent(int id, String username, String newPassword) {
        requireAdmin();
        validateId(id);
        String normalizedUsername = normalizeUsername(username);
        String passwordHash = null;
        if (newPassword != null && !newPassword.isBlank()) {
            validatePassword(newPassword);
            passwordHash = PasswordHasher.hash(newPassword);
        }
        try {
            switch (userDAO.updateAgent(id, normalizedUsername, passwordHash)) {
                case UPDATED -> {
                }
                case NOT_FOUND -> throw new BusinessException("Compte agent introuvable.");
            }
        } catch (DataAccessException exception) {
            if (hasMySqlErrorCode(exception, 1062)) {
                throw new BusinessException("Ce nom d'utilisateur est déjà utilisé.");
            }
            throw exception;
        }
    }

    public void setAgentActive(int id, boolean active) {
        requireAdmin();
        validateId(id);
        switch (userDAO.setAgentActive(id, active)) {
            case UPDATED -> {
            }
            case NOT_FOUND -> throw new BusinessException("Compte agent introuvable.");
        }
    }

    private String normalizeUsername(String username) {
        if (username == null || username.isBlank()) {
            throw new BusinessException("Le nom d'utilisateur est obligatoire.");
        }
        String normalized = username.trim();
        if (normalized.length() < 3 || normalized.length() > 50) {
            throw new BusinessException("Le nom d'utilisateur doit contenir entre 3 et 50 caractères.");
        }
        if (!normalized.matches("[A-Za-z0-9._-]+")) {
            throw new BusinessException("Le nom d'utilisateur ne peut contenir que des lettres, chiffres, point, tiret et souligné.");
        }
        return normalized;
    }

    private void validatePassword(String password) {
        if (password == null || password.isBlank() || password.length() < MIN_PASSWORD_LENGTH
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BusinessException("Le mot de passe doit contenir entre 8 et 72 caractères.");
        }
    }

    private void validateId(int id) {
        if (id <= 0) {
            throw new BusinessException("L'identifiant du compte agent est invalide.");
        }
    }

    private void requireAdmin() {
        User user = SessionManager.getCurrentUser();
        if (user == null || !user.isActive()) {
            throw new BusinessException("Vous devez être connecté avec un compte actif.");
        }
        if (user.getRole() != Role.ADMIN) {
            throw new BusinessException("Seuls les administrateurs peuvent gérer les comptes agents.");
        }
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

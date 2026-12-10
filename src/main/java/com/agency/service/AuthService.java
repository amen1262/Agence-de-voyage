package com.agency.service;

import com.agency.dao.UserDAO;
import com.agency.exception.BusinessException;
import com.agency.model.User;
import com.agency.security.PasswordHasher;
import com.agency.security.SessionManager;

public class AuthService {

    private static final String BAD_CREDENTIALS = "Identifiants incorrects.";

    private final UserDAO userDAO;

    public AuthService() {
        this(new UserDAO());
    }

    public AuthService(UserDAO userDAO) {
        this.userDAO = userDAO;
    }

    public User login(String username, String password) {
        String normalizedUsername = username == null ? "" : username.trim();
        User user = userDAO.findByUsername(normalizedUsername)
                .orElseThrow(() -> new BusinessException(BAD_CREDENTIALS));

        if (!PasswordHasher.verify(password, user.getPasswordHash())) {
            throw new BusinessException(BAD_CREDENTIALS);
        }

        // Vérifié APRÈS le mot de passe : on ne révèle pas qu'un compte
        // est désactivé à quelqu'un qui ne connaît pas son mot de passe.
        if (!user.isActive()) {
            throw new BusinessException("Ce compte est désactivé. Contactez l'administrateur.");
        }

        SessionManager.login(user);
        return user;
    }

    public void logout() {
        SessionManager.logout();
    }
}
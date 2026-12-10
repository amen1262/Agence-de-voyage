package com.agency.dao;

import com.agency.config.DatabaseConnection;
import com.agency.exception.DataAccessException;
import com.agency.model.User;
import com.agency.model.enums.Role;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class UserDAO {

    private static final String FIND_BY_USERNAME =
            "SELECT id, username, password_hash, role, status FROM users WHERE username = ?";
    private static final String AGENT_COLUMNS = "id, username, '' AS password_hash, role, status";

    public List<User> findAgents() {
        String sql = "SELECT " + AGENT_COLUMNS + " FROM users WHERE role = 'AGENT' ORDER BY username";
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            return mapAll(resultSet);
        } catch (SQLException exception) {
            throw new DataAccessException("Erreur lors de la récupération des comptes agents.", exception);
        }
    }

    public List<User> searchAgents(String query) {
        String sql = "SELECT " + AGENT_COLUMNS + " FROM users "
                + "WHERE role = 'AGENT' AND username LIKE ? ORDER BY username";
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, "%" + query + "%");
            try (ResultSet resultSet = statement.executeQuery()) {
                return mapAll(resultSet);
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Erreur lors de la recherche des comptes agents.", exception);
        }
    }

    public Optional<User> findAgentById(int id) {
        String sql = "SELECT " + AGENT_COLUMNS + " FROM users WHERE id = ? AND role = 'AGENT'";
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, id);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(map(resultSet)) : Optional.empty();
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Erreur lors de la recherche du compte agent.", exception);
        }
    }

    public User insertAgent(String username, String passwordHash) {
        String sql = "INSERT INTO users (username, password_hash, role, status) VALUES (?, ?, 'AGENT', 'ACTIVE')";
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, username);
            statement.setString(2, passwordHash);
            if (statement.executeUpdate() != 1) {
                throw new DataAccessException("La création du compte agent n'a affecté aucune ligne.");
            }
            try (ResultSet generatedKeys = statement.getGeneratedKeys()) {
                if (!generatedKeys.next()) {
                    throw new DataAccessException("La base de données n'a pas retourné l'identifiant du compte.");
                }
                return new User(generatedKeys.getInt(1), username, "", Role.AGENT, User.ACTIVE);
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Erreur lors de la création du compte agent.", exception);
        }
    }

    public MutationResult updateAgent(int id, String username, String passwordHash) {
        String sql = passwordHash == null
                ? "UPDATE users SET username = ? WHERE id = ? AND role = 'AGENT'"
                : "UPDATE users SET username = ?, password_hash = ? WHERE id = ? AND role = 'AGENT'";
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, username);
            if (passwordHash == null) {
                statement.setInt(2, id);
            } else {
                statement.setString(2, passwordHash);
                statement.setInt(3, id);
            }
            if (statement.executeUpdate() > 0) {
                return MutationResult.UPDATED;
            }
            return agentExists(connection, id) ? MutationResult.UPDATED : MutationResult.NOT_FOUND;
        } catch (SQLException exception) {
            throw new DataAccessException("Erreur lors de la modification du compte agent.", exception);
        }
    }

    public MutationResult setAgentActive(int id, boolean active) {
        String sql = "UPDATE users SET status = ? WHERE id = ? AND role = 'AGENT'";
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, active ? User.ACTIVE : "DISABLED");
            statement.setInt(2, id);
            if (statement.executeUpdate() > 0) {
                return MutationResult.UPDATED;
            }
            return agentExists(connection, id) ? MutationResult.UPDATED : MutationResult.NOT_FOUND;
        } catch (SQLException exception) {
            throw new DataAccessException("Erreur lors du changement de statut du compte agent.", exception);
        }
    }

    private boolean agentExists(Connection connection, int id) throws SQLException {
        try (PreparedStatement statement =
                     connection.prepareStatement("SELECT 1 FROM users WHERE id = ? AND role = 'AGENT'")) {
            statement.setInt(1, id);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        }
    }

    private List<User> mapAll(ResultSet resultSet) throws SQLException {
        List<User> users = new ArrayList<>();
        while (resultSet.next()) {
            users.add(map(resultSet));
        }
        return users;
    }

    public Optional<User> findByUsername(String username) {
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(FIND_BY_USERNAME)) {

            ps.setString(1, username);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(map(rs));
                }
                return Optional.empty();
            }
        } catch (SQLException e) {
            throw new DataAccessException("Erreur lors de la recherche de l'utilisateur", e);
        }
    }

    private User map(ResultSet rs) throws SQLException {
        return new User(
                rs.getInt("id"),
                rs.getString("username"),
                rs.getString("password_hash"),
                Role.valueOf(rs.getString("role")),
                rs.getString("status")
        );
    }

    public enum MutationResult {
        UPDATED,
        NOT_FOUND
    }
}
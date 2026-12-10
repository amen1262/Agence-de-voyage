package com.agency.dao;

import com.agency.config.DatabaseConnection;
import com.agency.exception.DataAccessException;
import com.agency.model.Client;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class ClientDAO {

    private static final String SELECT_COLUMNS = "id, last_name, first_name, email, phone, address";

    public List<Client> findAll() {
        String sql = "SELECT " + SELECT_COLUMNS + " FROM clients ORDER BY last_name, first_name";
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            return mapAll(resultSet);
        } catch (SQLException exception) {
            throw new DataAccessException("Erreur lors de la récupération des clients.", exception);
        }
    }

    public List<Client> search(String query) {
        String sql = "SELECT " + SELECT_COLUMNS + " FROM clients "
                + "WHERE last_name LIKE ? OR first_name LIKE ? OR email LIKE ? OR phone LIKE ? "
                + "OR CONCAT(first_name, ' ', last_name) LIKE ? "
                + "ORDER BY last_name, first_name";
        String pattern = "%" + query + "%";
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int index = 1; index <= 5; index++) {
                statement.setString(index, pattern);
            }
            try (ResultSet resultSet = statement.executeQuery()) {
                return mapAll(resultSet);
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Erreur lors de la recherche des clients.", exception);
        }
    }

    public Optional<Client> findById(int id) {
        String sql = "SELECT " + SELECT_COLUMNS + " FROM clients WHERE id = ?";
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, id);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(map(resultSet)) : Optional.empty();
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Erreur lors de la recherche du client.", exception);
        }
    }

    public boolean existsById(int id) {
        String sql = "SELECT 1 FROM clients WHERE id = ?";
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, id);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Erreur lors de la vérification du client.", exception);
        }
    }

    public boolean existsByEmail(String email, int excludedClientId) {
        String sql = "SELECT 1 FROM clients WHERE email = ? AND id <> ?";
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, email);
            statement.setInt(2, excludedClientId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Erreur lors de la vérification de l'adresse email.", exception);
        }
    }

    public int insert(Client client) {
        String sql = "INSERT INTO clients (last_name, first_name, email, phone, address) "
                + "VALUES (?, ?, ?, ?, ?)";
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            setClientFields(statement, client);
            if (statement.executeUpdate() != 1) {
                throw new DataAccessException("La création du client n'a affecté aucune ligne.");
            }
            try (ResultSet generatedKeys = statement.getGeneratedKeys()) {
                if (generatedKeys.next()) {
                    return generatedKeys.getInt(1);
                }
                throw new DataAccessException("La base de données n'a pas retourné l'identifiant du client.");
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Erreur lors de la création du client.", exception);
        }
    }

    public boolean update(Client client) {
        String sql = "UPDATE clients SET last_name = ?, first_name = ?, email = ?, phone = ?, address = ? "
                + "WHERE id = ?";
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            setClientFields(statement, client);
            statement.setInt(6, client.getId());
            return statement.executeUpdate() > 0;
        } catch (SQLException exception) {
            throw new DataAccessException("Erreur lors de la modification du client.", exception);
        }
    }

    public boolean delete(int id) {
        String sql = "DELETE FROM clients WHERE id = ?";
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, id);
            return statement.executeUpdate() > 0;
        } catch (SQLException exception) {
            throw new DataAccessException("Erreur lors de la suppression du client.", exception);
        }
    }

    private void setClientFields(PreparedStatement statement, Client client) throws SQLException {
        statement.setString(1, client.getLastName());
        statement.setString(2, client.getFirstName());
        statement.setString(3, client.getEmail());
        statement.setString(4, client.getPhone());
        statement.setString(5, client.getAddress());
    }

    private List<Client> mapAll(ResultSet resultSet) throws SQLException {
        List<Client> clients = new ArrayList<>();
        while (resultSet.next()) {
            clients.add(map(resultSet));
        }
        return clients;
    }

    private Client map(ResultSet resultSet) throws SQLException {
        return new Client(
                resultSet.getInt("id"),
                resultSet.getString("last_name"),
                resultSet.getString("first_name"),
                resultSet.getString("email"),
                resultSet.getString("phone"),
                resultSet.getString("address")
        );
    }
}

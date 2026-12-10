package com.agency.dao;

import com.agency.config.DatabaseConnection;
import com.agency.exception.DataAccessException;
import com.agency.model.Voyage;
import com.agency.model.enums.VoyageStatus;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class VoyageDAO {

    private static final String SELECT_COLUMNS = "v.id, v.destination, v.description, v.departure_date, "
            + "v.return_date, v.price, v.total_capacity, v.status, "
            + "(SELECT COALESCE(SUM(r.number_of_places), 0) FROM reservations r "
            + "WHERE r.voyage_id = v.id AND r.status = 'CONFIRMED') AS reserved_places";

    public List<Voyage> findAll() {
        String sql = "SELECT " + SELECT_COLUMNS + " FROM voyages v "
                + "ORDER BY v.departure_date, v.destination";
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            return mapAll(resultSet);
        } catch (SQLException exception) {
            throw new DataAccessException("Erreur lors de la récupération des voyages.", exception);
        }
    }

    public List<Voyage> search(String query) {
        String sql = "SELECT " + SELECT_COLUMNS + " FROM voyages v "
                + "WHERE v.destination LIKE ? OR v.description LIKE ? "
                + "ORDER BY v.departure_date, v.destination";
        String pattern = "%" + query + "%";
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, pattern);
            statement.setString(2, pattern);
            try (ResultSet resultSet = statement.executeQuery()) {
                return mapAll(resultSet);
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Erreur lors de la recherche des voyages.", exception);
        }
    }

    public Optional<Voyage> findById(int id) {
        String sql = "SELECT " + SELECT_COLUMNS + " FROM voyages v WHERE v.id = ?";
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, id);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(map(resultSet)) : Optional.empty();
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Erreur lors de la recherche du voyage.", exception);
        }
    }

    public int insert(Voyage voyage) {
        String sql = "INSERT INTO voyages (destination, description, departure_date, return_date, "
                + "price, total_capacity, status) VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            setVoyageFields(statement, voyage);
            if (statement.executeUpdate() != 1) {
                throw new DataAccessException("La création du voyage n'a affecté aucune ligne.");
            }
            try (ResultSet generatedKeys = statement.getGeneratedKeys()) {
                if (generatedKeys.next()) {
                    return generatedKeys.getInt(1);
                }
                throw new DataAccessException("La base de données n'a pas retourné l'identifiant du voyage.");
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Erreur lors de la création du voyage.", exception);
        }
    }

    public UpdateResult update(Voyage voyage) {
        String lockSql = "SELECT departure_date, return_date FROM voyages WHERE id = ? FOR UPDATE";
        String updateSql = "UPDATE voyages SET destination = ?, description = ?, departure_date = ?, "
                + "return_date = ?, price = ?, total_capacity = ?, status = ? WHERE id = ?";
        try (Connection connection = DatabaseConnection.getConnection()) {
            boolean originalAutoCommit = connection.getAutoCommit();
            try {
                connection.setAutoCommit(false);
                Date currentDeparture;
                Date currentReturn;
                try (PreparedStatement statement = connection.prepareStatement(lockSql)) {
                    statement.setInt(1, voyage.getId());
                    try (ResultSet resultSet = statement.executeQuery()) {
                        if (!resultSet.next()) {
                            connection.rollback();
                            return UpdateResult.NOT_FOUND;
                        }
                        currentDeparture = resultSet.getDate("departure_date");
                        currentReturn = resultSet.getDate("return_date");
                    }
                }

                ReservationSummary summary = reservationSummary(connection, voyage.getId());
                if (voyage.getTotalCapacity() < summary.confirmedPlaces()) {
                    connection.rollback();
                    return UpdateResult.CAPACITY_BELOW_RESERVED;
                }
                boolean datesChanged = !voyage.getDepartureDate().equals(currentDeparture.toLocalDate())
                        || !voyage.getReturnDate().equals(currentReturn.toLocalDate());
                if (datesChanged && summary.hasReservations()) {
                    connection.rollback();
                    return UpdateResult.DATES_HAVE_RESERVATIONS;
                }

                try (PreparedStatement statement = connection.prepareStatement(updateSql)) {
                    setVoyageFields(statement, voyage);
                    statement.setInt(8, voyage.getId());
                    statement.executeUpdate();
                }
                connection.commit();
                return UpdateResult.UPDATED;
            } catch (SQLException | RuntimeException exception) {
                rollback(connection, exception);
                throw exception;
            } finally {
                connection.setAutoCommit(originalAutoCommit);
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Erreur lors de la modification du voyage.", exception);
        }
    }

    public DeleteResult delete(int id) {
        String lockSql = "SELECT id FROM voyages WHERE id = ? FOR UPDATE";
        String deleteSql = "DELETE FROM voyages WHERE id = ?";
        try (Connection connection = DatabaseConnection.getConnection()) {
            boolean originalAutoCommit = connection.getAutoCommit();
            try {
                connection.setAutoCommit(false);
                try (PreparedStatement statement = connection.prepareStatement(lockSql)) {
                    statement.setInt(1, id);
                    try (ResultSet resultSet = statement.executeQuery()) {
                        if (!resultSet.next()) {
                            connection.rollback();
                            return DeleteResult.NOT_FOUND;
                        }
                    }
                }
                if (reservationSummary(connection, id).hasReservations()) {
                    connection.rollback();
                    return DeleteResult.HAS_RESERVATIONS;
                }
                try (PreparedStatement statement = connection.prepareStatement(deleteSql)) {
                    statement.setInt(1, id);
                    if (statement.executeUpdate() != 1) {
                        connection.rollback();
                        return DeleteResult.NOT_FOUND;
                    }
                }
                connection.commit();
                return DeleteResult.DELETED;
            } catch (SQLException | RuntimeException exception) {
                rollback(connection, exception);
                throw exception;
            } finally {
                connection.setAutoCommit(originalAutoCommit);
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Erreur lors de la suppression du voyage.", exception);
        }
    }

    private ReservationSummary reservationSummary(Connection connection, int voyageId) throws SQLException {
        String sql = "SELECT COALESCE(SUM(CASE WHEN status = 'CONFIRMED' THEN number_of_places ELSE 0 END), 0) "
                + "AS confirmed_places, COUNT(*) AS reservation_count FROM reservations WHERE voyage_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, voyageId);
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return new ReservationSummary(resultSet.getLong("confirmed_places"),
                        resultSet.getLong("reservation_count") > 0);
            }
        }
    }

    private void setVoyageFields(PreparedStatement statement, Voyage voyage) throws SQLException {
        statement.setString(1, voyage.getDestination());
        statement.setString(2, voyage.getDescription());
        statement.setDate(3, Date.valueOf(voyage.getDepartureDate()));
        statement.setDate(4, Date.valueOf(voyage.getReturnDate()));
        statement.setBigDecimal(5, voyage.getPrice());
        statement.setInt(6, voyage.getTotalCapacity());
        statement.setString(7, voyage.getStatus().name());
    }

    private List<Voyage> mapAll(ResultSet resultSet) throws SQLException {
        List<Voyage> voyages = new ArrayList<>();
        while (resultSet.next()) {
            voyages.add(map(resultSet));
        }
        return voyages;
    }

    private Voyage map(ResultSet resultSet) throws SQLException {
        return new Voyage(
                resultSet.getInt("id"),
                resultSet.getString("destination"),
                resultSet.getString("description"),
                resultSet.getDate("departure_date").toLocalDate(),
                resultSet.getDate("return_date").toLocalDate(),
                resultSet.getBigDecimal("price"),
                resultSet.getInt("total_capacity"),
                readReservedPlaces(resultSet),
                VoyageStatus.valueOf(resultSet.getString("status"))
        );
    }

    private int readReservedPlaces(ResultSet resultSet) throws SQLException {
        long reservedPlaces = resultSet.getLong("reserved_places");
        if (reservedPlaces > Integer.MAX_VALUE) {
            throw new SQLException("Le nombre de places réservées dépasse la capacité maximale représentable.");
        }
        return (int) reservedPlaces;
    }

    private void rollback(Connection connection, Throwable exception) {
        try {
            connection.rollback();
        } catch (SQLException rollbackException) {
            exception.addSuppressed(rollbackException);
        }
    }

    private record ReservationSummary(long confirmedPlaces, boolean hasReservations) {
    }

    public enum UpdateResult {
        UPDATED,
        NOT_FOUND,
        CAPACITY_BELOW_RESERVED,
        DATES_HAVE_RESERVATIONS
    }

    public enum DeleteResult {
        DELETED,
        NOT_FOUND,
        HAS_RESERVATIONS
    }
}

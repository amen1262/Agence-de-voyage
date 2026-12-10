package com.agency.dao;

import com.agency.config.DatabaseConnection;
import com.agency.exception.DataAccessException;
import com.agency.model.Reservation;
import com.agency.model.enums.ReservationStatus;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class ReservationDAO {

    private static final BigDecimal MAX_AMOUNT = new BigDecimal("99999999.99");
    private static final String SELECT_COLUMNS = "r.id, r.client_id, "
            + "CONCAT(c.first_name, ' ', c.last_name) AS client_name, "
            + "c.email AS client_email, c.phone AS client_phone, c.address AS client_address, "
            + "r.voyage_id, v.destination, v.departure_date, v.return_date, "
            + "r.created_by_user_id, u.username AS created_by_username, "
            + "r.reservation_date, r.number_of_places, r.unit_price_at_booking, r.total_amount, r.status";
    private static final String SELECT_FROM = " FROM reservations r "
            + "JOIN clients c ON c.id = r.client_id "
            + "JOIN voyages v ON v.id = r.voyage_id "
            + "JOIN users u ON u.id = r.created_by_user_id ";

    public List<Reservation> findAll() {
        String sql = "SELECT " + SELECT_COLUMNS + SELECT_FROM
                + "ORDER BY r.reservation_date DESC, r.id DESC";
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            return mapAll(resultSet);
        } catch (SQLException exception) {
            throw new DataAccessException("Erreur lors de la récupération des réservations.", exception);
        }
    }

    public List<Reservation> search(String query) {
        String sql = "SELECT " + SELECT_COLUMNS + SELECT_FROM
                + "WHERE CAST(r.id AS CHAR) LIKE ? OR c.first_name LIKE ? OR c.last_name LIKE ? "
                + "OR CONCAT(c.first_name, ' ', c.last_name) LIKE ? OR c.email LIKE ? OR v.destination LIKE ? "
                + "ORDER BY r.reservation_date DESC, r.id DESC";
        String pattern = "%" + query + "%";
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int index = 1; index <= 6; index++) {
                statement.setString(index, pattern);
            }
            try (ResultSet resultSet = statement.executeQuery()) {
                return mapAll(resultSet);
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Erreur lors de la recherche des réservations.", exception);
        }
    }

    public Optional<Reservation> findById(int id) {
        String sql = "SELECT " + SELECT_COLUMNS + SELECT_FROM + "WHERE r.id = ?";
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, id);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(map(resultSet)) : Optional.empty();
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Erreur lors de la recherche de la réservation.", exception);
        }
    }

    public List<Reservation> findByClientId(int clientId) {
        String sql = "SELECT " + SELECT_COLUMNS + SELECT_FROM
                + "WHERE r.client_id = ? ORDER BY r.reservation_date DESC, r.id DESC";
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, clientId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return mapAll(resultSet);
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Erreur lors de la récupération de l'historique du client.", exception);
        }
    }

    public MutationResult create(int clientId, int voyageId, int userId, int numberOfPlaces) {
        String lockSql = "SELECT status, price, total_capacity FROM voyages WHERE id = ? FOR UPDATE";
        String insertSql = "INSERT INTO reservations "
                + "(client_id, voyage_id, created_by_user_id, number_of_places, unit_price_at_booking, total_amount) "
                + "VALUES (?, ?, ?, ?, ?, ?)";
        try (Connection connection = DatabaseConnection.getConnection()) {
            boolean originalAutoCommit = connection.getAutoCommit();
            try {
                connection.setAutoCommit(false);
                LockedVoyage voyage = lockVoyage(connection, lockSql, voyageId);
                if (voyage == null) {
                    connection.rollback();
                    return MutationResult.of(MutationStatus.VOYAGE_NOT_FOUND);
                }
                if (!"ACTIVE".equals(voyage.status())) {
                    connection.rollback();
                    return MutationResult.of(MutationStatus.VOYAGE_DISABLED);
                }
                if (numberOfPlaces > voyage.capacity() - confirmedPlaces(connection, voyageId, 0)) {
                    connection.rollback();
                    return MutationResult.of(MutationStatus.NOT_ENOUGH_PLACES);
                }
                BigDecimal total = calculateTotal(voyage.price(), numberOfPlaces);
                if (total == null) {
                    connection.rollback();
                    return MutationResult.of(MutationStatus.AMOUNT_EXCEEDS_LIMIT);
                }

                int reservationId;
                try (PreparedStatement statement = connection.prepareStatement(
                        insertSql, Statement.RETURN_GENERATED_KEYS)) {
                    statement.setInt(1, clientId);
                    statement.setInt(2, voyageId);
                    statement.setInt(3, userId);
                    statement.setInt(4, numberOfPlaces);
                    statement.setBigDecimal(5, voyage.price());
                    statement.setBigDecimal(6, total);
                    if (statement.executeUpdate() != 1) {
                        throw new SQLException("La création de la réservation n'a affecté aucune ligne.");
                    }
                    try (ResultSet generatedKeys = statement.getGeneratedKeys()) {
                        if (!generatedKeys.next()) {
                            throw new SQLException("La base de données n'a pas retourné l'identifiant de la réservation.");
                        }
                        reservationId = generatedKeys.getInt(1);
                    }
                }
                Reservation reservation = findById(connection, reservationId)
                        .orElseThrow(() -> new SQLException("La réservation créée est introuvable."));
                connection.commit();
                return MutationResult.success(MutationStatus.CREATED, reservation);
            } catch (SQLException | RuntimeException exception) {
                rollback(connection, exception);
                throw exception;
            } finally {
                connection.setAutoCommit(originalAutoCommit);
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Erreur lors de la création de la réservation.", exception);
        }
    }

    public MutationResult update(int reservationId, int clientId, int voyageId, int numberOfPlaces) {
        String lockReservationSql = "SELECT voyage_id, client_id, status, unit_price_at_booking "
                + "FROM reservations WHERE id = ? FOR UPDATE";
        String lockVoyageSql = "SELECT status, price, total_capacity FROM voyages WHERE id = ? FOR UPDATE";
        String updateSql = "UPDATE reservations SET client_id = ?, voyage_id = ?, number_of_places = ?, "
                + "unit_price_at_booking = ?, total_amount = ? WHERE id = ?";
        try (Connection connection = DatabaseConnection.getConnection()) {
            boolean originalAutoCommit = connection.getAutoCommit();
            try {
                connection.setAutoCommit(false);
                int oldVoyageId;
                int oldClientId;
                ReservationStatus status;
                BigDecimal oldUnitPrice;
                try (PreparedStatement statement = connection.prepareStatement(lockReservationSql)) {
                    statement.setInt(1, reservationId);
                    try (ResultSet resultSet = statement.executeQuery()) {
                        if (!resultSet.next()) {
                            connection.rollback();
                            return MutationResult.of(MutationStatus.NOT_FOUND);
                        }
                        oldVoyageId = resultSet.getInt("voyage_id");
                        oldClientId = resultSet.getInt("client_id");
                        status = ReservationStatus.valueOf(resultSet.getString("status"));
                        oldUnitPrice = resultSet.getBigDecimal("unit_price_at_booking");
                    }
                }
                if (status != ReservationStatus.CONFIRMED) {
                    connection.rollback();
                    return MutationResult.of(MutationStatus.ALREADY_CANCELLED);
                }

                LockedVoyage voyage = lockVoyage(connection, lockVoyageSql, voyageId);
                if (voyage == null) {
                    connection.rollback();
                    return MutationResult.of(MutationStatus.VOYAGE_NOT_FOUND);
                }
                if (oldVoyageId != voyageId && !"ACTIVE".equals(voyage.status())) {
                    connection.rollback();
                    return MutationResult.of(MutationStatus.VOYAGE_DISABLED);
                }
                long placesReserved = confirmedPlaces(connection, voyageId, reservationId);
                if (numberOfPlaces > voyage.capacity() - placesReserved) {
                    connection.rollback();
                    return MutationResult.of(MutationStatus.NOT_ENOUGH_PLACES);
                }

                BigDecimal unitPrice = oldVoyageId == voyageId ? oldUnitPrice : voyage.price();
                BigDecimal total = calculateTotal(unitPrice, numberOfPlaces);
                if (total == null) {
                    connection.rollback();
                    return MutationResult.of(MutationStatus.AMOUNT_EXCEEDS_LIMIT);
                }
                BigDecimal paidAmount = paidAmount(connection, reservationId);
                if (paidAmount.signum() > 0
                        && (oldVoyageId != voyageId || oldClientId != clientId)) {
                    connection.rollback();
                    return MutationResult.of(MutationStatus.PAYMENTS_PREVENT_RELATION_CHANGE);
                }
                if (total.compareTo(paidAmount) < 0) {
                    connection.rollback();
                    return MutationResult.of(MutationStatus.PAYMENTS_EXCEED_TOTAL);
                }

                try (PreparedStatement statement = connection.prepareStatement(updateSql)) {
                    statement.setInt(1, clientId);
                    statement.setInt(2, voyageId);
                    statement.setInt(3, numberOfPlaces);
                    statement.setBigDecimal(4, unitPrice);
                    statement.setBigDecimal(5, total);
                    statement.setInt(6, reservationId);
                    if (statement.executeUpdate() != 1) {
                        connection.rollback();
                        return MutationResult.of(MutationStatus.NOT_FOUND);
                    }
                }
                Reservation reservation = findById(connection, reservationId)
                        .orElseThrow(() -> new SQLException("La réservation modifiée est introuvable."));
                connection.commit();
                return MutationResult.success(MutationStatus.UPDATED, reservation);
            } catch (SQLException | RuntimeException exception) {
                rollback(connection, exception);
                throw exception;
            } finally {
                connection.setAutoCommit(originalAutoCommit);
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Erreur lors de la modification de la réservation.", exception);
        }
    }

    public MutationStatus cancel(int reservationId) {
        String lockReservationSql = "SELECT voyage_id, status FROM reservations WHERE id = ? FOR UPDATE";
        String lockVoyageSql = "SELECT id FROM voyages WHERE id = ? FOR UPDATE";
        String updateSql = "UPDATE reservations SET status = 'CANCELLED' WHERE id = ?";
        try (Connection connection = DatabaseConnection.getConnection()) {
            boolean originalAutoCommit = connection.getAutoCommit();
            try {
                connection.setAutoCommit(false);
                int voyageId;
                try (PreparedStatement statement = connection.prepareStatement(lockReservationSql)) {
                    statement.setInt(1, reservationId);
                    try (ResultSet resultSet = statement.executeQuery()) {
                        if (!resultSet.next()) {
                            connection.rollback();
                            return MutationStatus.NOT_FOUND;
                        }
                        voyageId = resultSet.getInt("voyage_id");
                        if (ReservationStatus.CANCELLED.name().equals(resultSet.getString("status"))) {
                            connection.rollback();
                            return MutationStatus.ALREADY_CANCELLED;
                        }
                    }
                }
                try (PreparedStatement statement = connection.prepareStatement(lockVoyageSql)) {
                    statement.setInt(1, voyageId);
                    try (ResultSet resultSet = statement.executeQuery()) {
                        if (!resultSet.next()) {
                            connection.rollback();
                            return MutationStatus.VOYAGE_NOT_FOUND;
                        }
                    }
                }
                if (paidAmount(connection, reservationId).signum() > 0) {
                    connection.rollback();
                    return MutationStatus.HAS_PAYMENTS;
                }
                try (PreparedStatement statement = connection.prepareStatement(updateSql)) {
                    statement.setInt(1, reservationId);
                    if (statement.executeUpdate() != 1) {
                        connection.rollback();
                        return MutationStatus.NOT_FOUND;
                    }
                }
                connection.commit();
                return MutationStatus.CANCELLED;
            } catch (SQLException | RuntimeException exception) {
                rollback(connection, exception);
                throw exception;
            } finally {
                connection.setAutoCommit(originalAutoCommit);
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Erreur lors de l'annulation de la réservation.", exception);
        }
    }

    private LockedVoyage lockVoyage(Connection connection, String sql, int voyageId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, voyageId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next()
                        ? new LockedVoyage(resultSet.getString("status"),
                        resultSet.getBigDecimal("price"), resultSet.getInt("total_capacity"))
                        : null;
            }
        }
    }

    private long confirmedPlaces(Connection connection, int voyageId, int excludedReservationId)
            throws SQLException {
        String sql = "SELECT COALESCE(SUM(number_of_places), 0) FROM reservations "
                + "WHERE voyage_id = ? AND status = 'CONFIRMED' AND id <> ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, voyageId);
            statement.setInt(2, excludedReservationId);
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return resultSet.getLong(1);
            }
        }
    }

    private BigDecimal paidAmount(Connection connection, int reservationId) throws SQLException {
        String sql = "SELECT COALESCE(SUM(amount), 0) FROM payments WHERE reservation_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, reservationId);
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return resultSet.getBigDecimal(1);
            }
        }
    }

    private BigDecimal calculateTotal(BigDecimal unitPrice, int numberOfPlaces) {
        BigDecimal total = unitPrice.multiply(BigDecimal.valueOf(numberOfPlaces));
        return total.compareTo(MAX_AMOUNT) <= 0 ? total : null;
    }

    private Optional<Reservation> findById(Connection connection, int id) throws SQLException {
        String sql = "SELECT " + SELECT_COLUMNS + SELECT_FROM + "WHERE r.id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, id);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(map(resultSet)) : Optional.empty();
            }
        }
    }

    private List<Reservation> mapAll(ResultSet resultSet) throws SQLException {
        List<Reservation> reservations = new ArrayList<>();
        while (resultSet.next()) {
            reservations.add(map(resultSet));
        }
        return reservations;
    }

    private Reservation map(ResultSet resultSet) throws SQLException {
        Timestamp reservationDate = resultSet.getTimestamp("reservation_date");
        return new Reservation(
                resultSet.getInt("id"),
                resultSet.getInt("client_id"),
                resultSet.getString("client_name"),
                resultSet.getString("client_email"),
                resultSet.getString("client_phone"),
                resultSet.getString("client_address"),
                resultSet.getInt("voyage_id"),
                resultSet.getString("destination"),
                resultSet.getDate("departure_date").toLocalDate(),
                resultSet.getDate("return_date").toLocalDate(),
                resultSet.getInt("created_by_user_id"),
                resultSet.getString("created_by_username"),
                reservationDate.toLocalDateTime(),
                resultSet.getInt("number_of_places"),
                resultSet.getBigDecimal("unit_price_at_booking"),
                resultSet.getBigDecimal("total_amount"),
                ReservationStatus.valueOf(resultSet.getString("status"))
        );
    }

    private void rollback(Connection connection, Throwable exception) {
        try {
            connection.rollback();
        } catch (SQLException rollbackException) {
            exception.addSuppressed(rollbackException);
        }
    }

    private record LockedVoyage(String status, BigDecimal price, int capacity) {
    }

    public enum MutationStatus {
        CREATED,
        UPDATED,
        CANCELLED,
        NOT_FOUND,
        VOYAGE_NOT_FOUND,
        HAS_PAYMENTS,
        VOYAGE_DISABLED,
        NOT_ENOUGH_PLACES,
        ALREADY_CANCELLED,
        PAYMENTS_EXCEED_TOTAL,
        PAYMENTS_PREVENT_RELATION_CHANGE,
        AMOUNT_EXCEEDS_LIMIT
    }

    public record MutationResult(MutationStatus status, Reservation reservation) {
        private static MutationResult of(MutationStatus status) {
            return new MutationResult(status, null);
        }

        private static MutationResult success(MutationStatus status, Reservation reservation) {
            return new MutationResult(status, reservation);
        }
    }
}

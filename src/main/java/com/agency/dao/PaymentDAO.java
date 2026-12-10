package com.agency.dao;

import com.agency.config.DatabaseConnection;
import com.agency.exception.DataAccessException;
import com.agency.model.Payment;
import com.agency.model.enums.PaymentMethod;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

public class PaymentDAO {

    private static final BigDecimal MAX_AMOUNT = new BigDecimal("99999999.99");

    public List<Payment> findByReservationId(int reservationId) {
        String sql = "SELECT id, reservation_id, amount, payment_date, method "
                + "FROM payments WHERE reservation_id = ? ORDER BY payment_date, id";
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, reservationId);
            try (ResultSet resultSet = statement.executeQuery()) {
                List<Payment> payments = new ArrayList<>();
                while (resultSet.next()) {
                    payments.add(map(resultSet));
                }
                return payments;
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Erreur lors de la récupération des paiements.", exception);
        }
    }

    public MutationResult create(int reservationId, BigDecimal amount, PaymentMethod method) {
        String lockSql = "SELECT status, total_amount FROM reservations WHERE id = ? FOR UPDATE";
        String insertSql = "INSERT INTO payments (reservation_id, amount, method) VALUES (?, ?, ?)";
        try (Connection connection = DatabaseConnection.getConnection()) {
            boolean originalAutoCommit = connection.getAutoCommit();
            try {
                connection.setAutoCommit(false);
                BigDecimal totalAmount;
                try (PreparedStatement statement = connection.prepareStatement(lockSql)) {
                    statement.setInt(1, reservationId);
                    try (ResultSet resultSet = statement.executeQuery()) {
                        if (!resultSet.next()) {
                            connection.rollback();
                            return MutationResult.of(MutationStatus.RESERVATION_NOT_FOUND);
                        }
                        if (!"CONFIRMED".equals(resultSet.getString("status"))) {
                            connection.rollback();
                            return MutationResult.of(MutationStatus.RESERVATION_CANCELLED);
                        }
                        totalAmount = resultSet.getBigDecimal("total_amount");
                    }
                }

                BigDecimal paidAmount = paidAmount(connection, reservationId);
                if (amount.compareTo(totalAmount.subtract(paidAmount)) > 0) {
                    connection.rollback();
                    return MutationResult.of(MutationStatus.AMOUNT_EXCEEDS_BALANCE);
                }

                int paymentId;
                try (PreparedStatement statement = connection.prepareStatement(
                        insertSql, Statement.RETURN_GENERATED_KEYS)) {
                    statement.setInt(1, reservationId);
                    statement.setBigDecimal(2, amount);
                    statement.setString(3, method.name());
                    if (statement.executeUpdate() != 1) {
                        throw new SQLException("La création du paiement n'a affecté aucune ligne.");
                    }
                    try (ResultSet generatedKeys = statement.getGeneratedKeys()) {
                        if (!generatedKeys.next()) {
                            throw new SQLException("La base de données n'a pas retourné l'identifiant du paiement.");
                        }
                        paymentId = generatedKeys.getInt(1);
                    }
                }
                Payment payment = findById(connection, paymentId);
                connection.commit();
                return MutationResult.success(payment);
            } catch (SQLException | RuntimeException exception) {
                rollback(connection, exception);
                throw exception;
            } finally {
                connection.setAutoCommit(originalAutoCommit);
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Erreur lors de l'enregistrement du paiement.", exception);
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

    private Payment findById(Connection connection, int id) throws SQLException {
        String sql = "SELECT id, reservation_id, amount, payment_date, method FROM payments WHERE id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, id);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    throw new SQLException("Le paiement enregistré est introuvable.");
                }
                return map(resultSet);
            }
        }
    }

    private Payment map(ResultSet resultSet) throws SQLException {
        Timestamp paymentDate = resultSet.getTimestamp("payment_date");
        return new Payment(
                resultSet.getInt("id"),
                resultSet.getInt("reservation_id"),
                resultSet.getBigDecimal("amount"),
                paymentDate.toLocalDateTime(),
                PaymentMethod.valueOf(resultSet.getString("method"))
        );
    }

    private void rollback(Connection connection, Throwable exception) {
        try {
            connection.rollback();
        } catch (SQLException rollbackException) {
            exception.addSuppressed(rollbackException);
        }
    }

    public enum MutationStatus {
        CREATED,
        RESERVATION_NOT_FOUND,
        RESERVATION_CANCELLED,
        AMOUNT_EXCEEDS_BALANCE
    }

    public record MutationResult(MutationStatus status, Payment payment) {
        private static MutationResult of(MutationStatus status) {
            return new MutationResult(status, null);
        }

        private static MutationResult success(Payment payment) {
            return new MutationResult(MutationStatus.CREATED, payment);
        }
    }
}

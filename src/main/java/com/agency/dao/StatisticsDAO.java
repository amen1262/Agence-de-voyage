package com.agency.dao;

import com.agency.config.DatabaseConnection;
import com.agency.exception.DataAccessException;
import com.agency.model.StatisticsReport;
import com.agency.model.StatisticsReport.DestinationSales;
import com.agency.model.StatisticsReport.MonthlySales;
import com.agency.model.StatisticsReport.Summary;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class StatisticsDAO {

    public StatisticsReport load(LocalDate from, LocalDate to) {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return new StatisticsReport(
                    loadSummary(connection, from, to),
                    loadDestinationSales(connection, from, to),
                    loadMonthlySales(connection, from, to));
        } catch (SQLException exception) {
            throw new DataAccessException("Erreur lors du chargement des statistiques.", exception);
        }
    }

    private Summary loadSummary(Connection connection, LocalDate from, LocalDate to) throws SQLException {
        String sql = "SELECT COUNT(*) AS reservation_count, "
                + "COALESCE(SUM(CASE WHEN status = 'CONFIRMED' THEN 1 ELSE 0 END), 0) AS confirmed_count, "
                + "COALESCE(SUM(CASE WHEN status = 'CANCELLED' THEN 1 ELSE 0 END), 0) AS cancelled_count, "
                + "COALESCE(SUM(CASE WHEN status = 'CONFIRMED' THEN total_amount ELSE 0 END), 0) "
                + "AS reserved_amount FROM reservations "
                + "WHERE reservation_date >= ? AND reservation_date < DATE_ADD(?, INTERVAL 1 DAY)";
        long reservationCount;
        long confirmedCount;
        long cancelledCount;
        BigDecimal reservedAmount;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            setDateRange(statement, from, to);
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                reservationCount = resultSet.getLong("reservation_count");
                confirmedCount = resultSet.getLong("confirmed_count");
                cancelledCount = resultSet.getLong("cancelled_count");
                reservedAmount = resultSet.getBigDecimal("reserved_amount");
            }
        }
        return new Summary(reservationCount, confirmedCount, cancelledCount,
                reservedAmount, loadReceivedAmount(connection, from, to));
    }

    private BigDecimal loadReceivedAmount(Connection connection, LocalDate from, LocalDate to)
            throws SQLException {
        String sql = "SELECT COALESCE(SUM(amount), 0) FROM payments "
                + "WHERE payment_date >= ? AND payment_date < DATE_ADD(?, INTERVAL 1 DAY)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            setDateRange(statement, from, to);
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return resultSet.getBigDecimal(1);
            }
        }
    }

    private List<DestinationSales> loadDestinationSales(Connection connection, LocalDate from, LocalDate to)
            throws SQLException {
        Map<Integer, DestinationTotals> totalsByVoyage = new LinkedHashMap<>();
        String reservationsSql = "SELECT v.id, v.destination, COUNT(r.id) AS reservation_count, "
                + "COALESCE(SUM(r.number_of_places), 0) AS places_reserved, "
                + "COALESCE(SUM(r.total_amount), 0) AS reserved_amount "
                + "FROM reservations r JOIN voyages v ON v.id = r.voyage_id "
                + "WHERE r.status = 'CONFIRMED' AND r.reservation_date >= ? "
                + "AND r.reservation_date < DATE_ADD(?, INTERVAL 1 DAY) "
                + "GROUP BY v.id, v.destination";
        try (PreparedStatement statement = connection.prepareStatement(reservationsSql)) {
            setDateRange(statement, from, to);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    totalsByVoyage.put(resultSet.getInt("id"),
                            new DestinationTotals(
                                    resultSet.getString("destination"),
                                    resultSet.getLong("reservation_count"),
                                    resultSet.getLong("places_reserved"),
                                    resultSet.getBigDecimal("reserved_amount"),
                                    BigDecimal.ZERO));
                }
            }
        }

        String paymentsSql = "SELECT v.id, v.destination, COALESCE(SUM(p.amount), 0) AS received_amount "
                + "FROM payments p JOIN reservations r ON r.id = p.reservation_id "
                + "JOIN voyages v ON v.id = r.voyage_id "
                + "WHERE p.payment_date >= ? AND p.payment_date < DATE_ADD(?, INTERVAL 1 DAY) "
                + "GROUP BY v.id, v.destination";
        try (PreparedStatement statement = connection.prepareStatement(paymentsSql)) {
            setDateRange(statement, from, to);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    int voyageId = resultSet.getInt("id");
                    DestinationTotals existing = totalsByVoyage.get(voyageId);
                    if (existing == null) {
                        totalsByVoyage.put(voyageId, new DestinationTotals(
                                resultSet.getString("destination"), 0, 0,
                                BigDecimal.ZERO, resultSet.getBigDecimal("received_amount")));
                    } else {
                        totalsByVoyage.put(voyageId, existing.withReceivedAmount(
                                resultSet.getBigDecimal("received_amount")));
                    }
                }
            }
        }

        List<DestinationSales> sales = new ArrayList<>();
        for (DestinationTotals totals : totalsByVoyage.values()) {
            sales.add(new DestinationSales(totals.destination(), totals.reservationCount(),
                    totals.placesReserved(), totals.reservedAmount(), totals.receivedAmount()));
        }
        sales.sort(Comparator.comparing(DestinationSales::reservedAmount).reversed()
                .thenComparing(DestinationSales::destination));
        return sales;
    }

    private List<MonthlySales> loadMonthlySales(Connection connection, LocalDate from, LocalDate to)
            throws SQLException {
        String sql = "SELECT period, SUM(reserved_amount) AS reserved_amount, "
                + "SUM(received_amount) AS received_amount FROM ("
                + "SELECT DATE_FORMAT(reservation_date, '%Y-%m') AS period, "
                + "SUM(CASE WHEN status = 'CONFIRMED' THEN total_amount ELSE 0 END) AS reserved_amount, "
                + "0 AS received_amount FROM reservations "
                + "WHERE reservation_date >= ? AND reservation_date < DATE_ADD(?, INTERVAL 1 DAY) "
                + "GROUP BY DATE_FORMAT(reservation_date, '%Y-%m') "
                + "UNION ALL "
                + "SELECT DATE_FORMAT(payment_date, '%Y-%m') AS period, "
                + "0 AS reserved_amount, SUM(amount) AS received_amount FROM payments "
                + "WHERE payment_date >= ? AND payment_date < DATE_ADD(?, INTERVAL 1 DAY) "
                + "GROUP BY DATE_FORMAT(payment_date, '%Y-%m')"
                + ") monthly GROUP BY period ORDER BY period";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            setDateRange(statement, from, to);
            setDateRange(statement, from, to, 3);
            try (ResultSet resultSet = statement.executeQuery()) {
                List<MonthlySales> sales = new ArrayList<>();
                while (resultSet.next()) {
                    sales.add(new MonthlySales(resultSet.getString("period"),
                            resultSet.getBigDecimal("reserved_amount"),
                            resultSet.getBigDecimal("received_amount")));
                }
                return sales;
            }
        }
    }

    private void setDateRange(PreparedStatement statement, LocalDate from, LocalDate to)
            throws SQLException {
        setDateRange(statement, from, to, 1);
    }

    private void setDateRange(PreparedStatement statement, LocalDate from, LocalDate to, int startIndex)
            throws SQLException {
        statement.setDate(startIndex, Date.valueOf(from));
        statement.setDate(startIndex + 1, Date.valueOf(to));
    }

    private record DestinationTotals(
            String destination,
            long reservationCount,
            long placesReserved,
            BigDecimal reservedAmount,
            BigDecimal receivedAmount) {

        private DestinationTotals withReceivedAmount(BigDecimal amount) {
            return new DestinationTotals(destination, reservationCount, placesReserved, reservedAmount, amount);
        }
    }
}

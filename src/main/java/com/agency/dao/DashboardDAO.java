package com.agency.dao;

import com.agency.config.DatabaseConnection;
import com.agency.exception.DataAccessException;
import com.agency.model.DashboardOverview;
import com.agency.model.Reservation;
import com.agency.model.Voyage;
import com.agency.model.enums.ReservationStatus;
import com.agency.model.enums.VoyageStatus;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

public class DashboardDAO {

    private static final String RESERVATION_COLUMNS = "r.id, r.client_id, "
            + "CONCAT(c.first_name, ' ', c.last_name) AS client_name, "
            + "c.email AS client_email, c.phone AS client_phone, c.address AS client_address, "
            + "r.voyage_id, v.destination, v.departure_date, v.return_date, "
            + "r.created_by_user_id, u.username AS created_by_username, "
            + "r.reservation_date, r.number_of_places, r.unit_price_at_booking, r.total_amount, r.status";
    private static final String RESERVATION_FROM = " FROM reservations r "
            + "JOIN clients c ON c.id = r.client_id "
            + "JOIN voyages v ON v.id = r.voyage_id "
            + "JOIN users u ON u.id = r.created_by_user_id ";
    private static final String VOYAGE_COLUMNS = "v.id, v.destination, v.description, v.departure_date, "
            + "v.return_date, v.price, v.total_capacity, v.status, "
            + "(SELECT COALESCE(SUM(r.number_of_places), 0) FROM reservations r "
            + "WHERE r.voyage_id = v.id AND r.status = 'CONFIRMED') AS reserved_places";

    public DashboardOverview loadOverview() {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return new DashboardOverview(
                    loadSummary(connection),
                    loadRecentReservations(connection),
                    loadUpcomingVoyages(connection));
        } catch (SQLException exception) {
            throw new DataAccessException("Erreur lors du chargement du tableau de bord.", exception);
        }
    }

    private DashboardOverview.Summary loadSummary(Connection connection) throws SQLException {
        String sql = "SELECT (SELECT COUNT(*) FROM clients) AS client_count, "
                + "(SELECT COUNT(*) FROM reservations WHERE status = 'CONFIRMED') "
                + "AS confirmed_reservation_count, "
                + "(SELECT COUNT(*) FROM voyages WHERE status = 'ACTIVE') AS active_voyage_count";
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            resultSet.next();
            return new DashboardOverview.Summary(
                    resultSet.getLong("client_count"),
                    resultSet.getLong("confirmed_reservation_count"),
                    resultSet.getLong("active_voyage_count"));
        }
    }

    private List<Reservation> loadRecentReservations(Connection connection) throws SQLException {
        String sql = "SELECT " + RESERVATION_COLUMNS + RESERVATION_FROM
                + "ORDER BY r.reservation_date DESC, r.id DESC LIMIT 5";
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            List<Reservation> reservations = new ArrayList<>();
            while (resultSet.next()) {
                reservations.add(mapReservation(resultSet));
            }
            return reservations;
        }
    }

    private List<Voyage> loadUpcomingVoyages(Connection connection) throws SQLException {
        String sql = "SELECT " + VOYAGE_COLUMNS + " FROM voyages v "
                + "WHERE v.status = 'ACTIVE' AND v.departure_date >= CURRENT_DATE "
                + "ORDER BY v.departure_date, v.destination LIMIT 5";
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            List<Voyage> voyages = new ArrayList<>();
            while (resultSet.next()) {
                long reservedPlaces = resultSet.getLong("reserved_places");
                if (reservedPlaces > Integer.MAX_VALUE) {
                    throw new SQLException("Le nombre de places réservées dépasse la capacité représentable.");
                }
                Date departureDate = resultSet.getDate("departure_date");
                Date returnDate = resultSet.getDate("return_date");
                voyages.add(new Voyage(
                        resultSet.getInt("id"),
                        resultSet.getString("destination"),
                        resultSet.getString("description"),
                        departureDate.toLocalDate(),
                        returnDate.toLocalDate(),
                        resultSet.getBigDecimal("price"),
                        resultSet.getInt("total_capacity"),
                        (int) reservedPlaces,
                        VoyageStatus.valueOf(resultSet.getString("status"))));
            }
            return voyages;
        }
    }

    private Reservation mapReservation(ResultSet resultSet) throws SQLException {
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
                ReservationStatus.valueOf(resultSet.getString("status")));
    }
}

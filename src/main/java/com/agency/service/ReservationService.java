package com.agency.service;

import com.agency.dao.ReservationDAO;
import com.agency.exception.BusinessException;
import com.agency.exception.DataAccessException;
import com.agency.model.Reservation;
import com.agency.model.User;
import com.agency.security.SessionManager;

import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class ReservationService {

    private final ReservationDAO reservationDAO;

    public ReservationService() {
        this(new ReservationDAO());
    }

    public ReservationService(ReservationDAO reservationDAO) {
        this.reservationDAO = Objects.requireNonNull(reservationDAO, "reservationDAO");
    }

    public List<Reservation> findAllReservations() {
        requireAuthenticatedUser();
        return reservationDAO.findAll();
    }

    public List<Reservation> searchReservations(String query) {
        requireAuthenticatedUser();
        String normalizedQuery = query == null ? "" : query.trim();
        return normalizedQuery.isEmpty() ? reservationDAO.findAll() : reservationDAO.search(normalizedQuery);
    }

    public Optional<Reservation> findReservationById(int id) {
        requireAuthenticatedUser();
        validateId(id);
        return reservationDAO.findById(id);
    }

    public Reservation createReservation(int clientId, int voyageId, int numberOfPlaces) {
        User user = requireAuthenticatedUser();
        validateBooking(clientId, voyageId, numberOfPlaces);
        try {
            ReservationDAO.MutationResult result =
                    reservationDAO.create(clientId, voyageId, user.getId(), numberOfPlaces);
            return handleMutation(result);
        } catch (DataAccessException exception) {
            throw translateForeignKeyViolation(exception);
        }
    }

    public Reservation updateReservation(int id, int clientId, int voyageId, int numberOfPlaces) {
        requireAuthenticatedUser();
        validateId(id);
        validateBooking(clientId, voyageId, numberOfPlaces);
        try {
            ReservationDAO.MutationResult result =
                    reservationDAO.update(id, clientId, voyageId, numberOfPlaces);
            return handleMutation(result);
        } catch (DataAccessException exception) {
            throw translateForeignKeyViolation(exception);
        }
    }

    public void cancelReservation(int id) {
        requireAuthenticatedUser();
        validateId(id);
        switch (reservationDAO.cancel(id)) {
            case CANCELLED -> {
            }
            case NOT_FOUND -> throw new BusinessException("Réservation introuvable.");
            case ALREADY_CANCELLED -> throw new BusinessException("Cette réservation est déjà annulée.");
            case HAS_PAYMENTS -> throw new BusinessException(
                    "Cette réservation a déjà des paiements. Remboursez-les avant toute annulation.");
            case VOYAGE_NOT_FOUND -> throw new BusinessException(
                    "Le voyage associé à cette réservation est introuvable.");
            case CREATED, UPDATED, VOYAGE_DISABLED, NOT_ENOUGH_PLACES, PAYMENTS_EXCEED_TOTAL,
                    PAYMENTS_PREVENT_RELATION_CHANGE, AMOUNT_EXCEEDS_LIMIT ->
                    throw new IllegalStateException("Résultat de réservation inattendu.");
        }
    }

    private Reservation handleMutation(ReservationDAO.MutationResult result) {
        return switch (result.status()) {
            case CREATED, UPDATED -> result.reservation();
            case NOT_FOUND -> throw new BusinessException("Réservation introuvable.");
            case VOYAGE_NOT_FOUND -> throw new BusinessException("Voyage introuvable.");
            case VOYAGE_DISABLED -> throw new BusinessException("Ce voyage est désactivé et ne peut pas être réservé.");
            case NOT_ENOUGH_PLACES -> throw new BusinessException(
                    "Le nombre de places demandées dépasse les disponibilités de ce voyage.");
            case ALREADY_CANCELLED -> throw new BusinessException(
                    "Une réservation annulée ne peut pas être modifiée.");
            case HAS_PAYMENTS -> throw new BusinessException(
                    "Les paiements déjà enregistrés empêchent cette opération.");
            case PAYMENTS_EXCEED_TOTAL -> throw new BusinessException(
                    "Le nouveau montant de la réservation ne peut pas être inférieur aux paiements déjà enregistrés.");
            case PAYMENTS_PREVENT_RELATION_CHANGE -> throw new BusinessException(
                    "Le client ou le voyage ne peut pas être changé après l'enregistrement de paiements.");
            case AMOUNT_EXCEEDS_LIMIT -> throw new BusinessException(
                    "Le montant total dépasse la limite prise en charge par la base de données.");
            case CANCELLED -> throw new IllegalStateException("Résultat d'annulation inattendu.");
        };
    }

    private BusinessException translateForeignKeyViolation(DataAccessException exception) {
        if (hasMySqlErrorCode(exception, 1452)) {
            return new BusinessException(
                    "Le client, le voyage ou l'utilisateur associé n'existe plus. Actualisez les données.");
        }
        throw exception;
    }

    private User requireAuthenticatedUser() {
        User user = SessionManager.getCurrentUser();
        if (user == null || !user.isActive()) {
            throw new BusinessException("Vous devez être connecté avec un compte actif pour gérer les réservations.");
        }
        return user;
    }

    private void validateBooking(int clientId, int voyageId, int numberOfPlaces) {
        validateId(clientId);
        validateId(voyageId);
        if (numberOfPlaces <= 0) {
            throw new BusinessException("Le nombre de places doit être strictement positif.");
        }
    }

    private void validateId(int id) {
        if (id <= 0) {
            throw new BusinessException("L'identifiant demandé est invalide.");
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

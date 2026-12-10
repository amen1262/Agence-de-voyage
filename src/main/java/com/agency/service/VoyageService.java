package com.agency.service;

import com.agency.dao.VoyageDAO;
import com.agency.exception.BusinessException;
import com.agency.exception.DataAccessException;
import com.agency.model.User;
import com.agency.model.Voyage;
import com.agency.model.enums.Role;
import com.agency.security.SessionManager;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class VoyageService {

    private static final BigDecimal MAX_PRICE = new BigDecimal("99999999.99");
    private final VoyageDAO voyageDAO;

    public VoyageService() {
        this(new VoyageDAO());
    }

    public VoyageService(VoyageDAO voyageDAO) {
        this.voyageDAO = Objects.requireNonNull(voyageDAO, "voyageDAO");
    }

    public List<Voyage> findAllVoyages() {
        requireAuthenticatedUser();
        return voyageDAO.findAll();
    }

    public List<Voyage> searchVoyages(String query) {
        requireAuthenticatedUser();
        String normalizedQuery = query == null ? "" : query.trim();
        return normalizedQuery.isEmpty() ? voyageDAO.findAll() : voyageDAO.search(normalizedQuery);
    }

    public Optional<Voyage> findVoyageById(int id) {
        requireAuthenticatedUser();
        validateId(id);
        return voyageDAO.findById(id);
    }

    public Voyage createVoyage(Voyage voyage) {
        requireAdmin();
        Voyage preparedVoyage = prepareVoyageForPersistence(requireVoyage(voyage), 0);
        int id = voyageDAO.insert(preparedVoyage);
        return new Voyage(id, preparedVoyage.getDestination(), preparedVoyage.getDescription(),
                preparedVoyage.getDepartureDate(), preparedVoyage.getReturnDate(), preparedVoyage.getPrice(),
                preparedVoyage.getTotalCapacity(), 0, preparedVoyage.getStatus());
    }

    public void updateVoyage(Voyage voyage) {
        requireAdmin();
        requireVoyage(voyage);
        validateId(voyage.getId());
        Voyage preparedVoyage = prepareVoyageForPersistence(voyage, voyage.getId());
        switch (voyageDAO.update(preparedVoyage)) {
            case UPDATED -> {
            }
            case NOT_FOUND -> throw new BusinessException("Voyage introuvable.");
            case CAPACITY_BELOW_RESERVED -> throw new BusinessException(
                    "La capacité ne peut pas être inférieure au nombre de places déjà réservées.");
            case DATES_HAVE_RESERVATIONS -> throw new BusinessException(
                    "Les dates ne peuvent pas être modifiées car ce voyage possède un historique de réservations.");
        }
    }

    public void deleteVoyage(int id) {
        requireAdmin();
        validateId(id);
        try {
            switch (voyageDAO.delete(id)) {
                case DELETED -> {
                }
                case NOT_FOUND -> throw new BusinessException("Voyage introuvable.");
                case HAS_RESERVATIONS -> throw new BusinessException(
                        "Ce voyage ne peut pas être supprimé car il possède un historique de réservations.");
            }
        } catch (DataAccessException exception) {
            if (hasMySqlErrorCode(exception, 1451)) {
                throw new BusinessException(
                        "Ce voyage ne peut pas être supprimé car il possède un historique de réservations.");
            }
            throw exception;
        }
    }

    private Voyage prepareVoyageForPersistence(Voyage voyage, int id) {
        String destination = trimToNull(voyage.getDestination());
        if (destination == null) {
            throw new BusinessException("Une destination est nécessaire pour enregistrer le voyage.");
        }
        String description = trimToNull(voyage.getDescription());
        if (voyage.getDepartureDate() == null || voyage.getReturnDate() == null
                || !voyage.getReturnDate().isAfter(voyage.getDepartureDate())) {
            throw new BusinessException("La date de retour doit être postérieure à la date de départ.");
        }
        BigDecimal price = normalizePrice(voyage.getPrice());
        if (voyage.getTotalCapacity() <= 0) {
            throw new BusinessException("La capacité maximale doit être strictement positive.");
        }
        if (voyage.getStatus() == null) {
            throw new BusinessException("Le statut du voyage est invalide.");
        }

        return new Voyage(id, destination, description, voyage.getDepartureDate(), voyage.getReturnDate(),
                price, voyage.getTotalCapacity(), 0, voyage.getStatus());
    }

    private BigDecimal normalizePrice(BigDecimal price) {
        if (price == null) {
            throw new BusinessException("Le prix par personne est requis pour enregistrer le voyage.");
        }
        if (price.signum() <= 0) {
            throw new BusinessException("Le prix par personne doit être strictement positif.");
        }
        BigDecimal normalized;
        try {
            normalized = price.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException exception) {
            throw new BusinessException("Le prix ne respecte pas la précision monétaire autorisée.");
        }
        if (normalized.compareTo(MAX_PRICE) > 0) {
            throw new BusinessException("Le prix dépasse le montant maximal autorisé.");
        }
        return normalized;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim();
        return normalized.isEmpty() ? null : normalized;
    }

    private Voyage requireVoyage(Voyage voyage) {
        if (voyage == null) {
            throw new BusinessException("Les données du voyage sont manquantes.");
        }
        return voyage;
    }

    private void requireAuthenticatedUser() {
        if (!SessionManager.isLoggedIn()) {
            throw new BusinessException("Vous devez être connecté pour consulter les voyages.");
        }
    }

    private void requireAdmin() {
        User user = SessionManager.getCurrentUser();
        if (user == null) {
            throw new BusinessException("Vous devez être connecté pour gérer les voyages.");
        }
        if (user.getRole() != Role.ADMIN) {
            throw new BusinessException("Seuls les administrateurs peuvent gérer les voyages.");
        }
    }

    private void validateId(int id) {
        if (id <= 0) {
            throw new BusinessException("L'identifiant du voyage est invalide.");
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

package com.agency.service;

import com.agency.dao.PaymentDAO;
import com.agency.exception.BusinessException;
import com.agency.exception.DataAccessException;
import com.agency.model.Payment;
import com.agency.model.User;
import com.agency.model.enums.PaymentMethod;
import com.agency.security.SessionManager;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;

public class PaymentService {

    private static final BigDecimal MAX_AMOUNT = new BigDecimal("99999999.99");
    private final PaymentDAO paymentDAO;

    public PaymentService() {
        this(new PaymentDAO());
    }

    public PaymentService(PaymentDAO paymentDAO) {
        this.paymentDAO = Objects.requireNonNull(paymentDAO, "paymentDAO");
    }

    public List<Payment> findPaymentsForReservation(int reservationId) {
        requireAuthenticatedUser();
        validateReservationId(reservationId);
        return paymentDAO.findByReservationId(reservationId);
    }

    public Payment recordPayment(int reservationId, BigDecimal amount, PaymentMethod method) {
        requireAuthenticatedUser();
        validateReservationId(reservationId);
        BigDecimal normalizedAmount = validateAmount(amount);
        if (method == null) {
            throw new BusinessException("Le mode de paiement est obligatoire.");
        }

        try {
            PaymentDAO.MutationResult result = paymentDAO.create(reservationId, normalizedAmount, method);
            return switch (result.status()) {
                case CREATED -> result.payment();
                case RESERVATION_NOT_FOUND -> throw new BusinessException("Réservation introuvable.");
                case RESERVATION_CANCELLED -> throw new BusinessException(
                        "Un paiement ne peut pas être enregistré sur une réservation annulée.");
                case AMOUNT_EXCEEDS_BALANCE -> throw new BusinessException(
                        "Le montant dépasse le solde restant de la réservation.");
            };
        } catch (DataAccessException exception) {
            if (hasMySqlErrorCode(exception, 1452)) {
                throw new BusinessException("La réservation n'existe plus. Actualisez les données.");
            }
            throw exception;
        }
    }

    private BigDecimal validateAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new BusinessException("Le montant du paiement doit être strictement positif.");
        }
        BigDecimal normalized;
        try {
            normalized = amount.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException exception) {
            throw new BusinessException("Le montant ne respecte pas la précision monétaire autorisée.");
        }
        if (normalized.compareTo(MAX_AMOUNT) > 0) {
            throw new BusinessException("Le montant dépasse la limite autorisée par la base de données.");
        }
        return normalized;
    }

    private User requireAuthenticatedUser() {
        User user = SessionManager.getCurrentUser();
        if (user == null || !user.isActive()) {
            throw new BusinessException("Vous devez être connecté avec un compte actif pour gérer les paiements.");
        }
        return user;
    }

    private void validateReservationId(int reservationId) {
        if (reservationId <= 0) {
            throw new BusinessException("L'identifiant de la réservation est invalide.");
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

package com.agency.service;

import com.agency.dao.StatisticsDAO;
import com.agency.exception.BusinessException;
import com.agency.model.StatisticsReport;
import com.agency.model.User;
import com.agency.model.enums.Role;
import com.agency.security.SessionManager;

import java.time.LocalDate;
import java.util.Objects;

public class StatisticsService {

    private final StatisticsDAO statisticsDAO;

    public StatisticsService() {
        this(new StatisticsDAO());
    }

    public StatisticsService(StatisticsDAO statisticsDAO) {
        this.statisticsDAO = Objects.requireNonNull(statisticsDAO, "statisticsDAO");
    }

    public StatisticsReport loadStatistics(LocalDate from, LocalDate to) {
        requireAdmin();
        if (from == null || to == null) {
            throw new BusinessException("Veuillez renseigner les deux dates de la période.");
        }
        if (from.isAfter(to)) {
            throw new BusinessException("La date de début doit précéder ou être égale à la date de fin.");
        }
        return statisticsDAO.load(from, to);
    }

    private void requireAdmin() {
        User user = SessionManager.getCurrentUser();
        if (user == null || !user.isActive()) {
            throw new BusinessException("Vous devez être connecté avec un compte actif.");
        }
        if (user.getRole() != Role.ADMIN) {
            throw new BusinessException("Seuls les administrateurs peuvent consulter les statistiques.");
        }
    }
}

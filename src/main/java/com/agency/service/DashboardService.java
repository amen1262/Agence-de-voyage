package com.agency.service;

import com.agency.dao.DashboardDAO;
import com.agency.exception.BusinessException;
import com.agency.model.DashboardOverview;
import com.agency.model.User;
import com.agency.security.SessionManager;

import java.util.Objects;

public class DashboardService {

    private final DashboardDAO dashboardDAO;

    public DashboardService() {
        this(new DashboardDAO());
    }

    public DashboardService(DashboardDAO dashboardDAO) {
        this.dashboardDAO = Objects.requireNonNull(dashboardDAO, "dashboardDAO");
    }

    public DashboardOverview loadOverview() {
        User user = SessionManager.getCurrentUser();
        if (user == null || !user.isActive()) {
            throw new BusinessException("Vous devez être connecté avec un compte actif.");
        }
        return dashboardDAO.loadOverview();
    }
}

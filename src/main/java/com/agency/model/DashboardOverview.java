package com.agency.model;

import java.util.List;

public record DashboardOverview(
        Summary summary,
        List<Reservation> recentReservations,
        List<Voyage> upcomingVoyages) {

    public DashboardOverview {
        recentReservations = List.copyOf(recentReservations);
        upcomingVoyages = List.copyOf(upcomingVoyages);
    }

    public record Summary(long clientCount, long confirmedReservationCount, long activeVoyageCount) {
    }
}

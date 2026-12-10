package com.agency.model;

import java.math.BigDecimal;
import java.util.List;

public record StatisticsReport(
        Summary summary,
        List<DestinationSales> destinationSales,
        List<MonthlySales> monthlySales) {

    public StatisticsReport {
        destinationSales = List.copyOf(destinationSales);
        monthlySales = List.copyOf(monthlySales);
    }

    public record Summary(
            long reservationCount,
            long confirmedReservationCount,
            long cancelledReservationCount,
            BigDecimal reservedAmount,
            BigDecimal receivedAmount) {
    }

    public record DestinationSales(
            String destination,
            long reservationCount,
            long placesReserved,
            BigDecimal reservedAmount,
            BigDecimal receivedAmount) {
    }

    public record MonthlySales(
            String month,
            BigDecimal reservedAmount,
            BigDecimal receivedAmount) {
    }
}

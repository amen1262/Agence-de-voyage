package com.agency.model;

import com.agency.model.enums.ReservationStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public class Reservation {

    private final int id;
    private final int clientId;
    private final String clientName;
    private final String clientEmail;
    private final String clientPhone;
    private final String clientAddress;
    private final int voyageId;
    private final String destination;
    private final LocalDate departureDate;
    private final LocalDate returnDate;
    private final int createdByUserId;
    private final String createdByUsername;
    private final LocalDateTime reservationDate;
    private final int numberOfPlaces;
    private final BigDecimal unitPriceAtBooking;
    private final BigDecimal totalAmount;
    private final ReservationStatus status;

    public Reservation(int id, int clientId, String clientName, String clientEmail, String clientPhone,
                       String clientAddress, int voyageId, String destination, LocalDate departureDate,
                       LocalDate returnDate,
                       int createdByUserId, String createdByUsername, LocalDateTime reservationDate,
                       int numberOfPlaces, BigDecimal unitPriceAtBooking, BigDecimal totalAmount,
                       ReservationStatus status) {
        this.id = id;
        this.clientId = clientId;
        this.clientName = clientName;
        this.clientEmail = clientEmail;
        this.clientPhone = clientPhone;
        this.clientAddress = clientAddress;
        this.voyageId = voyageId;
        this.destination = destination;
        this.departureDate = departureDate;
        this.returnDate = returnDate;
        this.createdByUserId = createdByUserId;
        this.createdByUsername = createdByUsername;
        this.reservationDate = reservationDate;
        this.numberOfPlaces = numberOfPlaces;
        this.unitPriceAtBooking = unitPriceAtBooking;
        this.totalAmount = totalAmount;
        this.status = status;
    }

    public int getId() {
        return id;
    }

    public int getClientId() {
        return clientId;
    }

    public String getClientName() {
        return clientName;
    }

    public String getClientEmail() {
        return clientEmail;
    }

    public String getClientPhone() {
        return clientPhone;
    }

    public String getClientAddress() {
        return clientAddress;
    }

    public int getVoyageId() {
        return voyageId;
    }

    public String getDestination() {
        return destination;
    }

    public LocalDate getDepartureDate() {
        return departureDate;
    }

    public LocalDate getReturnDate() {
        return returnDate;
    }

    public int getCreatedByUserId() {
        return createdByUserId;
    }

    public String getCreatedByUsername() {
        return createdByUsername;
    }

    public LocalDateTime getReservationDate() {
        return reservationDate;
    }

    public int getNumberOfPlaces() {
        return numberOfPlaces;
    }

    public BigDecimal getUnitPriceAtBooking() {
        return unitPriceAtBooking;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public ReservationStatus getStatus() {
        return status;
    }
}

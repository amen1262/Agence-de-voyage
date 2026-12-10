package com.agency.model;

import com.agency.model.enums.VoyageStatus;

import java.math.BigDecimal;
import java.time.LocalDate;

public class Voyage {

    private final int id;
    private final String destination;
    private final String description;
    private final LocalDate departureDate;
    private final LocalDate returnDate;
    private final BigDecimal price;
    private final int totalCapacity;
    private final int reservedPlaces;
    private final VoyageStatus status;

    public Voyage(int id, String destination, String description, LocalDate departureDate,
                  LocalDate returnDate, BigDecimal price, int totalCapacity,
                  int reservedPlaces, VoyageStatus status) {
        this.id = id;
        this.destination = destination;
        this.description = description;
        this.departureDate = departureDate;
        this.returnDate = returnDate;
        this.price = price;
        this.totalCapacity = totalCapacity;
        this.reservedPlaces = reservedPlaces;
        this.status = status;
    }

    public Voyage(String destination, String description, LocalDate departureDate,
                  LocalDate returnDate, BigDecimal price, int totalCapacity, VoyageStatus status) {
        this(0, destination, description, departureDate, returnDate, price, totalCapacity, 0, status);
    }

    public int getId() {
        return id;
    }

    public String getDestination() {
        return destination;
    }

    public String getDescription() {
        return description;
    }

    public LocalDate getDepartureDate() {
        return departureDate;
    }

    public LocalDate getReturnDate() {
        return returnDate;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public int getTotalCapacity() {
        return totalCapacity;
    }

    public int getReservedPlaces() {
        return reservedPlaces;
    }

    public int getAvailablePlaces() {
        return totalCapacity - reservedPlaces;
    }

    public VoyageStatus getStatus() {
        return status;
    }
}

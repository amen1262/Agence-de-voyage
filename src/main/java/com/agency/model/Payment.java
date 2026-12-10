package com.agency.model;

import com.agency.model.enums.PaymentMethod;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class Payment {

    private final int id;
    private final int reservationId;
    private final BigDecimal amount;
    private final LocalDateTime paymentDate;
    private final PaymentMethod method;

    public Payment(int id, int reservationId, BigDecimal amount,
                   LocalDateTime paymentDate, PaymentMethod method) {
        this.id = id;
        this.reservationId = reservationId;
        this.amount = amount;
        this.paymentDate = paymentDate;
        this.method = method;
    }

    public int getId() {
        return id;
    }

    public int getReservationId() {
        return reservationId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public LocalDateTime getPaymentDate() {
        return paymentDate;
    }

    public PaymentMethod getMethod() {
        return method;
    }
}

CREATE DATABASE IF NOT EXISTS agence_voyage
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE agence_voyage;

CREATE TABLE users (
                       id            INT AUTO_INCREMENT PRIMARY KEY,
                       username      VARCHAR(50)  NOT NULL UNIQUE,
                       password_hash VARCHAR(255) NOT NULL,
                       role          ENUM('AGENT', 'ADMIN')      NOT NULL,
                       status        ENUM('ACTIVE', 'DISABLED')  NOT NULL DEFAULT 'ACTIVE'
);

CREATE TABLE clients (
                         id         INT AUTO_INCREMENT PRIMARY KEY,
                         last_name  VARCHAR(80)  NOT NULL,
                         first_name VARCHAR(80)  NOT NULL,
                         email      VARCHAR(120) NOT NULL UNIQUE,
                         phone      VARCHAR(30)  NOT NULL,
                         address    VARCHAR(255)
);

CREATE TABLE voyages (
                         id             INT AUTO_INCREMENT PRIMARY KEY,
                         destination    VARCHAR(100)  NOT NULL,
                         description    VARCHAR(1000),
                         departure_date DATE          NOT NULL,
                         return_date    DATE          NOT NULL,
                         price          DECIMAL(10,2) NOT NULL,
                         total_capacity INT           NOT NULL,
                         status         ENUM('ACTIVE', 'DISABLED') NOT NULL DEFAULT 'ACTIVE',
                         CONSTRAINT chk_voyage_price    CHECK (price > 0),
                         CONSTRAINT chk_voyage_capacity CHECK (total_capacity > 0),
                         CONSTRAINT chk_voyage_dates    CHECK (return_date > departure_date)
);

CREATE TABLE reservations (
                              id                   INT AUTO_INCREMENT PRIMARY KEY,
                              client_id            INT NOT NULL,
                              voyage_id            INT NOT NULL,
                              created_by_user_id   INT NOT NULL,
                              reservation_date     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                              number_of_places     INT NOT NULL,
                              unit_price_at_booking DECIMAL(10,2) NOT NULL,
                              total_amount         DECIMAL(10,2) NOT NULL,
                              status               ENUM('CONFIRMED', 'CANCELLED') NOT NULL DEFAULT 'CONFIRMED',
                              CONSTRAINT chk_res_places CHECK (number_of_places > 0),
                              CONSTRAINT fk_res_client  FOREIGN KEY (client_id)          REFERENCES clients(id)  ON DELETE RESTRICT,
                              CONSTRAINT fk_res_voyage  FOREIGN KEY (voyage_id)          REFERENCES voyages(id)  ON DELETE RESTRICT,
                              CONSTRAINT fk_res_user    FOREIGN KEY (created_by_user_id) REFERENCES users(id)    ON DELETE RESTRICT
);

CREATE TABLE payments (
                          id             INT AUTO_INCREMENT PRIMARY KEY,
                          reservation_id INT NOT NULL,
                          amount         DECIMAL(10,2) NOT NULL,
                          payment_date   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                          method         ENUM('CASH', 'CARD', 'BANK_TRANSFER', 'CHEQUE') NOT NULL,
                          CONSTRAINT chk_payment_amount CHECK (amount > 0),
                          CONSTRAINT fk_pay_reservation FOREIGN KEY (reservation_id) REFERENCES reservations(id) ON DELETE RESTRICT
);
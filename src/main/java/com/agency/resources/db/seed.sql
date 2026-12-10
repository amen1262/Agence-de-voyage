USE agence_voyage;

-- Comptes de test (DEV UNIQUEMENT) : à changer avant toute utilisation réelle.
-- admin / admin123   |   agent1 / agent123
-- Hashes BCrypt (coût 10, préfixe $2a$), vérifiés avant livraison.

INSERT INTO users (username, password_hash, role, status) VALUES
('admin',  '$2a$10$uTB55qZxEb835zWX3NS9oOA.1x6ScTAIVe7aCuQIqRvQE4OwRBmS', 'ADMIN', 'ACTIVE'),
('agent1', '$2a$10$usMYK0h2IEV/6xUpGfKThOQWqwQAsGwzGcz0X1SIwsLgl4zR1MrkO', 'AGENT', 'ACTIVE')
ON DUPLICATE KEY UPDATE username = users.username;

-- Données de démonstration : les enregistrements existants ne sont pas modifiés.
INSERT INTO clients (last_name, first_name, email, phone, address)
SELECT 'Ben Salem', 'Amira', 'amira.bensalem.demo@example.test', '+216 20 100 101', 'Tunis'
WHERE NOT EXISTS (SELECT 1 FROM clients WHERE email = 'amira.bensalem.demo@example.test');

INSERT INTO clients (last_name, first_name, email, phone, address)
SELECT 'Trabelsi', 'Youssef', 'youssef.trabelsi.demo@example.test', '+216 20 100 102', 'Sousse'
WHERE NOT EXISTS (SELECT 1 FROM clients WHERE email = 'youssef.trabelsi.demo@example.test');

INSERT INTO clients (last_name, first_name, email, phone, address)
SELECT 'Gharbi', 'Lina', 'lina.gharbi.demo@example.test', '+216 20 100 103', 'Sfax'
WHERE NOT EXISTS (SELECT 1 FROM clients WHERE email = 'lina.gharbi.demo@example.test');

INSERT INTO clients (last_name, first_name, email, phone, address)
SELECT 'Mansour', 'Karim', 'karim.mansour.demo@example.test', '+216 20 100 104', 'Nabeul'
WHERE NOT EXISTS (SELECT 1 FROM clients WHERE email = 'karim.mansour.demo@example.test');

INSERT INTO clients (last_name, first_name, email, phone, address)
SELECT 'Haddad', 'Salma', 'salma.haddad.demo@example.test', '+216 20 100 105', 'Monastir'
WHERE NOT EXISTS (SELECT 1 FROM clients WHERE email = 'salma.haddad.demo@example.test');

INSERT INTO voyages (destination, description, departure_date, return_date, price, total_capacity, status)
SELECT 'Rome', 'DEMO SEED - Séjour culturel au printemps', '2027-03-10', '2027-03-16', 1800.00, 20, 'ACTIVE'
WHERE NOT EXISTS (
    SELECT 1 FROM voyages
    WHERE destination = 'Rome' AND description = 'DEMO SEED - Séjour culturel au printemps'
);

INSERT INTO voyages (destination, description, departure_date, return_date, price, total_capacity, status)
SELECT 'Istanbul', 'DEMO SEED - Découverte entre deux continents', '2027-04-15', '2027-04-20', 950.00, 12, 'ACTIVE'
WHERE NOT EXISTS (
    SELECT 1 FROM voyages
    WHERE destination = 'Istanbul' AND description = 'DEMO SEED - Découverte entre deux continents'
);

INSERT INTO voyages (destination, description, departure_date, return_date, price, total_capacity, status)
SELECT 'Marrakech', 'DEMO SEED - Médina et désert', '2027-02-05', '2027-02-10', 1200.00, 10, 'ACTIVE'
WHERE NOT EXISTS (
    SELECT 1 FROM voyages
    WHERE destination = 'Marrakech' AND description = 'DEMO SEED - Médina et désert'
);

INSERT INTO voyages (destination, description, departure_date, return_date, price, total_capacity, status)
SELECT 'Tokyo', 'DEMO SEED - Japon en automne', '2027-09-01', '2027-09-10', 4500.00, 8, 'ACTIVE'
WHERE NOT EXISTS (
    SELECT 1 FROM voyages
    WHERE destination = 'Tokyo' AND description = 'DEMO SEED - Japon en automne'
);

INSERT INTO reservations
    (client_id, voyage_id, created_by_user_id, number_of_places, unit_price_at_booking, total_amount, status)
SELECT c.id, v.id, u.id, 2, v.price, v.price * 2, 'CONFIRMED'
FROM clients c
JOIN voyages v ON v.destination = 'Rome'
    AND v.description = 'DEMO SEED - Séjour culturel au printemps'
JOIN users u ON u.username = 'admin'
WHERE c.email = 'amira.bensalem.demo@example.test'
  AND NOT EXISTS (
      SELECT 1 FROM reservations r
      WHERE r.client_id = c.id AND r.voyage_id = v.id AND r.created_by_user_id = u.id
        AND r.number_of_places = 2 AND r.status = 'CONFIRMED'
  );

INSERT INTO reservations
    (client_id, voyage_id, created_by_user_id, number_of_places, unit_price_at_booking, total_amount, status)
SELECT c.id, v.id, u.id, 1, v.price, v.price, 'CONFIRMED'
FROM clients c
JOIN voyages v ON v.destination = 'Rome'
    AND v.description = 'DEMO SEED - Séjour culturel au printemps'
JOIN users u ON u.username = 'admin'
WHERE c.email = 'youssef.trabelsi.demo@example.test'
  AND NOT EXISTS (
      SELECT 1 FROM reservations r
      WHERE r.client_id = c.id AND r.voyage_id = v.id AND r.created_by_user_id = u.id
        AND r.number_of_places = 1 AND r.status = 'CONFIRMED'
  );

INSERT INTO reservations
    (client_id, voyage_id, created_by_user_id, number_of_places, unit_price_at_booking, total_amount, status)
SELECT c.id, v.id, u.id, 3, v.price, v.price * 3, 'CONFIRMED'
FROM clients c
JOIN voyages v ON v.destination = 'Istanbul'
    AND v.description = 'DEMO SEED - Découverte entre deux continents'
JOIN users u ON u.username = 'admin'
WHERE c.email = 'lina.gharbi.demo@example.test'
  AND NOT EXISTS (
      SELECT 1 FROM reservations r
      WHERE r.client_id = c.id AND r.voyage_id = v.id AND r.created_by_user_id = u.id
        AND r.number_of_places = 3 AND r.status = 'CONFIRMED'
  );

INSERT INTO reservations
    (client_id, voyage_id, created_by_user_id, number_of_places, unit_price_at_booking, total_amount, status)
SELECT c.id, v.id, u.id, 2, v.price, v.price * 2, 'CONFIRMED'
FROM clients c
JOIN voyages v ON v.destination = 'Marrakech'
    AND v.description = 'DEMO SEED - Médina et désert'
JOIN users u ON u.username = 'admin'
WHERE c.email = 'karim.mansour.demo@example.test'
  AND NOT EXISTS (
      SELECT 1 FROM reservations r
      WHERE r.client_id = c.id AND r.voyage_id = v.id AND r.created_by_user_id = u.id
        AND r.number_of_places = 2 AND r.status = 'CONFIRMED'
  );

INSERT INTO reservations
    (client_id, voyage_id, created_by_user_id, number_of_places, unit_price_at_booking, total_amount, status)
SELECT c.id, v.id, u.id, 1, v.price, v.price, 'CONFIRMED'
FROM clients c
JOIN voyages v ON v.destination = 'Tokyo'
    AND v.description = 'DEMO SEED - Japon en automne'
JOIN users u ON u.username = 'admin'
WHERE c.email = 'salma.haddad.demo@example.test'
  AND NOT EXISTS (
      SELECT 1 FROM reservations r
      WHERE r.client_id = c.id AND r.voyage_id = v.id AND r.created_by_user_id = u.id
        AND r.number_of_places = 1 AND r.status = 'CONFIRMED'
  );

INSERT INTO reservations
    (client_id, voyage_id, created_by_user_id, number_of_places, unit_price_at_booking, total_amount, status)
SELECT c.id, v.id, u.id, 1, v.price, v.price, 'CANCELLED'
FROM clients c
JOIN voyages v ON v.destination = 'Marrakech'
    AND v.description = 'DEMO SEED - Médina et désert'
JOIN users u ON u.username = 'admin'
WHERE c.email = 'amira.bensalem.demo@example.test'
  AND NOT EXISTS (
      SELECT 1 FROM reservations r
      WHERE r.client_id = c.id AND r.voyage_id = v.id AND r.created_by_user_id = u.id
        AND r.number_of_places = 1 AND r.status = 'CANCELLED'
  );

USE agence_voyage;

ALTER TABLE voyages
    ADD COLUMN description VARCHAR(1000) NULL AFTER destination;

-- Check for zero-priced or same-day/invalid trips before applying these constraints:
-- SELECT id, price FROM voyages WHERE price <= 0;
-- SELECT id, departure_date, return_date FROM voyages WHERE return_date <= departure_date;
ALTER TABLE voyages
    DROP CHECK chk_voyage_price,
    DROP CHECK chk_voyage_dates,
    ADD CONSTRAINT chk_voyage_price CHECK (price > 0),
    ADD CONSTRAINT chk_voyage_dates CHECK (return_date > departure_date);

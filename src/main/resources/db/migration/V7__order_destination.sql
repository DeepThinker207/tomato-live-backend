ALTER TABLE orders
    ADD COLUMN delivery_latitude numeric,
    ADD COLUMN delivery_longitude numeric,
    ADD CONSTRAINT valid_destination CHECK (
        (delivery_latitude IS NULL AND delivery_longitude IS NULL)
        OR (delivery_latitude IS NOT NULL AND delivery_longitude IS NOT NULL
            AND delivery_latitude BETWEEN -90 AND 90 AND delivery_longitude BETWEEN -180 AND 180)
    );

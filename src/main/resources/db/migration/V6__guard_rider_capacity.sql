ALTER TABLE rider_profiles ADD CONSTRAINT rider_capacity_limit
    CHECK (active_order_count + reserved_offer_count <= capacity);

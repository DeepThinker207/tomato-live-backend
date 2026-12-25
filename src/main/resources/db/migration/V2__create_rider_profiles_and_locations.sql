CREATE TABLE rider_profiles (
    user_id              UUID PRIMARY KEY REFERENCES users(id),
    capacity             INTEGER NOT NULL
        CONSTRAINT rider_profiles_capacity_check CHECK (capacity > 0),
    active_order_count   INTEGER NOT NULL DEFAULT 0
        CONSTRAINT rider_profiles_active_order_count_check CHECK (active_order_count >= 0),
    reserved_offer_count INTEGER NOT NULL DEFAULT 0
        CONSTRAINT rider_profiles_reserved_offer_count_check CHECK (reserved_offer_count >= 0),
    created_at           TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE rider_locations (
    user_id     UUID PRIMARY KEY REFERENCES rider_profiles(user_id),
    latitude    NUMERIC(9, 6) NOT NULL
        CONSTRAINT rider_locations_latitude_check CHECK (latitude BETWEEN -90 AND 90),
    longitude   NUMERIC(9, 6) NOT NULL
        CONSTRAINT rider_locations_longitude_check CHECK (longitude BETWEEN -180 AND 180),
    recorded_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TRIGGER trg_rider_profiles_updated_at BEFORE UPDATE ON rider_profiles
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_rider_locations_updated_at BEFORE UPDATE ON rider_locations
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

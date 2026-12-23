CREATE FUNCTION set_updated_at() RETURNS trigger AS $$
BEGIN
    NEW.updated_at = CURRENT_TIMESTAMP;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TABLE users (
    id            UUID PRIMARY KEY,
    name          VARCHAR(120) NOT NULL,
    email         VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role          VARCHAR(20) NOT NULL
        CONSTRAINT users_role_check CHECK (role IN ('CUSTOMER', 'RESTAURANT', 'RIDER', 'ADMIN')),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE restaurants (
    id            UUID PRIMARY KEY,
    owner_user_id UUID REFERENCES users(id),
    name          VARCHAR(200) NOT NULL,
    address       VARCHAR(500) NOT NULL,
    latitude      NUMERIC(9, 6) NOT NULL
        CONSTRAINT restaurants_latitude_check CHECK (latitude BETWEEN -90 AND 90),
    longitude     NUMERIC(9, 6) NOT NULL
        CONSTRAINT restaurants_longitude_check CHECK (longitude BETWEEN -180 AND 180),
    active        BOOLEAN NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_restaurants_active ON restaurants (active);
CREATE INDEX idx_restaurants_owner ON restaurants (owner_user_id);

CREATE TABLE orders (
    id                 UUID PRIMARY KEY,
    customer_id        UUID NOT NULL REFERENCES users(id),
    restaurant_id      UUID NOT NULL REFERENCES restaurants(id),
    status             VARCHAR(30) NOT NULL DEFAULT 'PAYMENT_PENDING'
        CONSTRAINT orders_status_check CHECK (
            status IN (
                'PAYMENT_PENDING', 'PLACED', 'ACCEPTED',
                'READY', 'PICKED_UP', 'DELIVERED', 'CANCELLED'
            )
        ),
    payment_status     VARCHAR(30) NOT NULL DEFAULT 'PENDING'
        CONSTRAINT orders_payment_status_check CHECK (
            payment_status IN ('PENDING', 'SUCCEEDED', 'FAILED', 'REFUNDED')
        ),
    total              NUMERIC(12, 2) NOT NULL
        CONSTRAINT orders_total_check CHECK (total >= 0),
    currency           VARCHAR(3) NOT NULL DEFAULT 'INR',
    cancellation_reason VARCHAR(500),
    created_at         TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_orders_customer_created ON orders (customer_id, created_at DESC);
CREATE INDEX idx_orders_restaurant_status ON orders (restaurant_id, status);
CREATE INDEX idx_orders_status_created ON orders (status, created_at);

CREATE TABLE order_items (
    id         UUID PRIMARY KEY,
    order_id   UUID NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    item_name  VARCHAR(200) NOT NULL,
    quantity   INTEGER NOT NULL
        CONSTRAINT order_items_quantity_check CHECK (quantity > 0),
    unit_price NUMERIC(12, 2) NOT NULL
        CONSTRAINT order_items_unit_price_check CHECK (unit_price >= 0),
    subtotal   NUMERIC(12, 2) NOT NULL
        CONSTRAINT order_items_subtotal_check CHECK (
            subtotal >= 0 AND subtotal = unit_price * quantity
        ),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_order_items_order ON order_items (order_id);

CREATE TABLE idempotency_records (
    id              UUID PRIMARY KEY,
    customer_id     UUID NOT NULL REFERENCES users(id),
    idempotency_key VARCHAR(128) NOT NULL,
    request_hash    CHAR(64) NOT NULL,
    order_id        UUID NOT NULL UNIQUE REFERENCES orders(id),
    response_data   JSONB NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_idempotency_customer_key UNIQUE (customer_id, idempotency_key)
);

CREATE INDEX idx_idempotency_customer_created ON idempotency_records (customer_id, created_at DESC);

CREATE TABLE order_status_history (
    id              UUID PRIMARY KEY,
    order_id        UUID NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    previous_status VARCHAR(30)
        CONSTRAINT order_status_history_previous_check CHECK (
            previous_status IS NULL OR previous_status IN (
                'PAYMENT_PENDING', 'PLACED', 'ACCEPTED',
                'READY', 'PICKED_UP', 'DELIVERED', 'CANCELLED'
            )
        ),
    new_status      VARCHAR(30) NOT NULL
        CONSTRAINT order_status_history_new_check CHECK (
            new_status IN (
                'PAYMENT_PENDING', 'PLACED', 'ACCEPTED',
                'READY', 'PICKED_UP', 'DELIVERED', 'CANCELLED'
            )
        ),
    changed_by      UUID REFERENCES users(id),
    reason          VARCHAR(500),
    changed_at      TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_order_status_history_order_changed ON order_status_history (order_id, changed_at);

CREATE TABLE dispatch_jobs (
    id           UUID PRIMARY KEY,
    order_id     UUID NOT NULL UNIQUE REFERENCES orders(id),
    status       VARCHAR(20) NOT NULL DEFAULT 'PENDING'
        CONSTRAINT dispatch_jobs_status_check CHECK (
            status IN ('PENDING', 'PROCESSING', 'COMPLETED', 'RETRY', 'FAILED')
        ),
    attempts     INTEGER NOT NULL DEFAULT 0
        CONSTRAINT dispatch_jobs_attempts_check CHECK (attempts >= 0),
    available_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    locked_at    TIMESTAMPTZ,
    locked_by    VARCHAR(100),
    last_error   TEXT,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_dispatch_jobs_status_available ON dispatch_jobs (status, available_at);

CREATE TRIGGER trg_users_updated_at BEFORE UPDATE ON users
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_restaurants_updated_at BEFORE UPDATE ON restaurants
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_orders_updated_at BEFORE UPDATE ON orders
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_order_items_updated_at BEFORE UPDATE ON order_items
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_idempotency_records_updated_at BEFORE UPDATE ON idempotency_records
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_order_status_history_updated_at BEFORE UPDATE ON order_status_history
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_dispatch_jobs_updated_at BEFORE UPDATE ON dispatch_jobs
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

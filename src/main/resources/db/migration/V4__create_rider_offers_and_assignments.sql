CREATE TABLE rider_offers (
    id           UUID PRIMARY KEY,
    order_id     UUID NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    rider_id     UUID NOT NULL REFERENCES users(id),
    status       VARCHAR(20) NOT NULL DEFAULT 'PENDING'
        CONSTRAINT rider_offers_status_check CHECK (
            status IN ('PENDING', 'ACCEPTED', 'EXPIRED', 'REJECTED', 'CANCELLED')
        ),
    offered_at   TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at   TIMESTAMPTZ NOT NULL,
    responded_at TIMESTAMPTZ,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_rider_offer_order_rider UNIQUE (order_id, rider_id)
);

CREATE UNIQUE INDEX uq_rider_offer_one_pending_per_order
    ON rider_offers (order_id) WHERE status = 'PENDING';
CREATE INDEX idx_rider_offers_rider_status ON rider_offers (rider_id, status, expires_at);
CREATE INDEX idx_rider_offers_order_status ON rider_offers (order_id, status);

CREATE TABLE order_assignments (
    id          UUID PRIMARY KEY,
    order_id    UUID NOT NULL UNIQUE REFERENCES orders(id) ON DELETE CASCADE,
    rider_id    UUID NOT NULL REFERENCES users(id),
    offer_id    UUID REFERENCES rider_offers(id),
    status      VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
        CONSTRAINT order_assignments_status_check CHECK (
            status IN ('ACTIVE', 'COMPLETED', 'CANCELLED')
        ),
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_order_assignments_rider_status ON order_assignments (rider_id, status);

CREATE TRIGGER trg_rider_offers_updated_at BEFORE UPDATE ON rider_offers
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_order_assignments_updated_at BEFORE UPDATE ON order_assignments
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

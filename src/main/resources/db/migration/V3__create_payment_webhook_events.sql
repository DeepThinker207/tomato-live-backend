CREATE TABLE payment_webhook_events (
    id                UUID PRIMARY KEY,
    provider_event_id VARCHAR(255) NOT NULL,
    event_type        VARCHAR(100) NOT NULL,
    order_id          UUID NOT NULL REFERENCES orders(id),
    amount            NUMERIC(12, 2) NOT NULL
        CONSTRAINT payment_webhook_events_amount_check CHECK (amount >= 0),
    request_hash      CHAR(64) NOT NULL,
    processed_at      TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_payment_webhook_provider_event UNIQUE (provider_event_id)
);

CREATE INDEX idx_payment_webhook_events_order ON payment_webhook_events (order_id);

CREATE TRIGGER set_payment_webhook_events_updated_at
    BEFORE UPDATE ON payment_webhook_events
    FOR EACH ROW
    EXECUTE FUNCTION set_updated_at();

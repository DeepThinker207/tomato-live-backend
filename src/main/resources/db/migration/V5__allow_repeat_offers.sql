-- Retain history while permitting a later round. The partial pending index still applies.
ALTER TABLE rider_offers DROP CONSTRAINT uq_rider_offer_order_rider;
CREATE INDEX idx_offer_history ON rider_offers (order_id, offered_at DESC);

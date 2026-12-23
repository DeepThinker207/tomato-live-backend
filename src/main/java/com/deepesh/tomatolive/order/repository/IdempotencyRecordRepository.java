package com.deepesh.tomatolive.order.repository;

import com.deepesh.tomatolive.order.entity.IdempotencyRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface IdempotencyRecordRepository extends JpaRepository<IdempotencyRecord, UUID> {

    Optional<IdempotencyRecord> findByCustomer_IdAndIdempotencyKey(UUID customerId, String idempotencyKey);
}

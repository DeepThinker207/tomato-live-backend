package com.deepesh.tomatolive.order.repository;

import java.util.UUID;

public interface IdempotencyLockRepository {

    void acquireCustomerKeyLock(UUID customerId, String idempotencyKey);
}

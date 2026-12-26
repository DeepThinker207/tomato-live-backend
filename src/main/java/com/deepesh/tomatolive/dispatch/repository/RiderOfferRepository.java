package com.deepesh.tomatolive.dispatch.repository;

import com.deepesh.tomatolive.dispatch.entity.RiderOffer;
import com.deepesh.tomatolive.dispatch.enums.RiderOfferStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RiderOfferRepository extends JpaRepository<RiderOffer, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from RiderOffer o where o.id = :id")
    Optional<RiderOffer> findByIdForUpdate(@Param("id") UUID id);

    @Query("select o.order.id from RiderOffer o where o.id = :id")
    Optional<UUID> findOrderIdById(@Param("id") UUID id);

    @Query("select distinct o.order.id from RiderOffer o where o.rider.id = :riderId "
            + "and o.status = :status and o.expiresAt <= :now order by o.order.id")
    List<UUID> findExpiredOrderIdsForRider(@Param("riderId") UUID riderId,
                                           @Param("status") RiderOfferStatus status,
                                           @Param("now") Instant now);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"order", "order.restaurant"})
    List<RiderOffer> findByRider_IdAndStatus(UUID riderId, RiderOfferStatus status);

    List<RiderOffer> findByOrder_IdAndStatus(UUID orderId, RiderOfferStatus status);

    List<RiderOffer> findByOrder_Customer_IdAndStatus(UUID customerId, RiderOfferStatus status);

    @Query("select o from RiderOffer o where o.rider.id = :riderId "
            + "and o.status = :status and o.expiresAt > :now order by o.offeredAt asc")
    List<RiderOffer> findActiveForRider(@Param("riderId") UUID riderId,
                                        @Param("status") RiderOfferStatus status,
                                        @Param("now") Instant now);

    List<RiderOffer> findByOrder_IdOrderByOfferedAtDesc(UUID orderId);
}

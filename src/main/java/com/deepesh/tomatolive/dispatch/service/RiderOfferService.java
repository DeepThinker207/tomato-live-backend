package com.deepesh.tomatolive.dispatch.service;

import com.deepesh.tomatolive.common.enums.Role;
import com.deepesh.tomatolive.common.exception.ApiException;
import com.deepesh.tomatolive.common.exception.ErrorCode;
import com.deepesh.tomatolive.dispatch.dto.AcceptOfferResponse;
import com.deepesh.tomatolive.dispatch.dto.RiderOffersResponse;
import com.deepesh.tomatolive.dispatch.entity.OrderAssignment;
import com.deepesh.tomatolive.dispatch.entity.RiderOffer;
import com.deepesh.tomatolive.dispatch.enums.RiderOfferStatus;
import com.deepesh.tomatolive.dispatch.repository.DispatchJobRepository;
import com.deepesh.tomatolive.dispatch.repository.OrderAssignmentRepository;
import com.deepesh.tomatolive.dispatch.repository.RiderOfferRepository;
import com.deepesh.tomatolive.order.entity.Order;
import com.deepesh.tomatolive.order.enums.OrderStatus;
import com.deepesh.tomatolive.order.repository.OrderRepository;
import com.deepesh.tomatolive.rider.entity.RiderProfile;
import com.deepesh.tomatolive.rider.repository.RiderProfileRepository;
import com.deepesh.tomatolive.security.AuthenticatedActor;
import com.deepesh.tomatolive.user.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class RiderOfferService {

    private final RiderOfferRepository riderOfferRepository;
    private final OrderAssignmentRepository orderAssignmentRepository;
    private final DispatchJobRepository dispatchJobRepository;
    private final OrderRepository orderRepository;
    private final RiderProfileRepository riderProfileRepository;
    private final UserRepository userRepository;

    public RiderOfferService(RiderOfferRepository riderOfferRepository,
                             OrderAssignmentRepository orderAssignmentRepository,
                             DispatchJobRepository dispatchJobRepository,
                             OrderRepository orderRepository,
                             RiderProfileRepository riderProfileRepository,
                             UserRepository userRepository) {
        this.riderOfferRepository = riderOfferRepository;
        this.orderAssignmentRepository = orderAssignmentRepository;
        this.dispatchJobRepository = dispatchJobRepository;
        this.orderRepository = orderRepository;
        this.riderProfileRepository = riderProfileRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public RiderOffersResponse getOffers(AuthenticatedActor actor, UUID riderId) {
        requireRider(actor, riderId);
        Instant now = Instant.now();
        expirePendingOffersForRider(riderId, now);

        List<RiderOffersResponse.OfferItem> offers = riderOfferRepository
                .findActiveForRider(riderId, RiderOfferStatus.PENDING, now)
                .stream()
                .map(offer -> new RiderOffersResponse.OfferItem(
                        offer.getId().toString(), offer.getOrder().getId().toString()))
                .toList();
        return new RiderOffersResponse(offers);
    }

    private static final class ExpiredOffer extends ApiException {
        ExpiredOffer() { super(ErrorCode.OFFER_EXPIRED); }
    }

    @Transactional(noRollbackFor = ExpiredOffer.class)
    public AcceptOfferResponse acceptOffer(AuthenticatedActor actor, UUID riderId, UUID offerId) {
        requireRider(actor, riderId);

        UUID orderId = riderOfferRepository.findOrderIdById(offerId)
                .orElseThrow(() -> new ApiException(ErrorCode.OFFER_NOT_FOUND));

        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ApiException(ErrorCode.ORDER_NOT_FOUND));
        RiderProfile profile = riderProfileRepository.findByIdForUpdate(riderId)
                .orElseThrow(() -> new ApiException(ErrorCode.RIDER_NOT_FOUND));
        RiderOffer offer = riderOfferRepository.findByIdForUpdate(offerId)
                .orElseThrow(() -> new ApiException(ErrorCode.OFFER_NOT_FOUND));

        if (!offer.getRider().getId().equals(riderId)) {
            throw new ApiException(ErrorCode.OFFER_ACCESS_DENIED);
        }

        Instant now = Instant.now();
        if (offer.getStatus() != RiderOfferStatus.PENDING) {
            throw new ApiException(ErrorCode.OFFER_NOT_PENDING);
        }
        if (!offer.getExpiresAt().isAfter(now)) {
            offer.expire(now);
            profile.releaseReservation();
            riderOfferRepository.save(offer);
            riderProfileRepository.save(profile);
            throw new ExpiredOffer();
        }
        if (order.getStatus() != OrderStatus.READY) {
            throw new ApiException(ErrorCode.INVALID_ORDER_TRANSITION);
        }
        if (orderAssignmentRepository.existsByOrder_Id(orderId)) {
            throw new ApiException(ErrorCode.ORDER_ALREADY_ASSIGNED);
        }
        if (profile.getReservedOfferCount() <= 0 || profile.getActiveOrderCount() >= profile.getCapacity()) {
            throw new ApiException(ErrorCode.OFFER_NOT_PENDING);
        }

        try {
            offer.accept(now);
            profile.activateReservation();
            riderOfferRepository.save(offer);
            riderProfileRepository.save(profile);
            orderAssignmentRepository.save(new OrderAssignment(
                    UUID.randomUUID(), order, userRepository.getReferenceById(riderId), offer, now));
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(ErrorCode.ORDER_ALREADY_ASSIGNED);
        }

        dispatchJobRepository.findByOrder_Id(orderId).ifPresent(job -> {
            job.markCompleted();
            dispatchJobRepository.save(job);
        });

        return new AcceptOfferResponse(
                offer.getId().toString(), orderId.toString(), riderId.toString(), offer.getStatus().name());
    }

    // The dispatch transaction already holds the order lock. Only one pending offer can exist.
    java.util.Optional<RiderOffer> retainLiveOffer(UUID orderId, Instant now) {
        var pending = riderOfferRepository.findByOrder_IdAndStatus(orderId, RiderOfferStatus.PENDING);
        if (pending.isEmpty()) return java.util.Optional.empty();
        var offer = pending.getFirst();
        if (offer.getExpiresAt().isAfter(now)) return java.util.Optional.of(offer);
        expireOffer(offer, now);
        return java.util.Optional.empty();
    }

    @Transactional
    public void expirePendingOffersForRider(UUID riderId, Instant now) {
        // Acquire every order lock in database UUID order before touching the profile.
        // Otherwise a second acceptance can hold the next order while waiting on this rider.
        var ids = riderOfferRepository.findExpiredOrderIdsForRider(riderId, RiderOfferStatus.PENDING, now);
        ids.forEach(orderRepository::findByIdForUpdate);
        for (UUID id : ids) {
            riderOfferRepository.findByOrder_IdAndStatus(id, RiderOfferStatus.PENDING).stream()
                    .filter(offer -> offer.getRider().getId().equals(riderId))
                    .filter(offer -> !offer.getExpiresAt().isAfter(now))
                    .forEach(offer -> expireOffer(offer, now));
        }
    }

    private void expireOffer(RiderOffer offer, Instant now) {
        RiderProfile profile = riderProfileRepository.findByIdForUpdate(offer.getRider().getId())
                .orElseThrow(() -> new ApiException(ErrorCode.RIDER_NOT_FOUND));
        offer.expire(now);
        profile.releaseReservation();
        riderOfferRepository.save(offer);
        riderProfileRepository.save(profile);
    }

    private void requireRider(AuthenticatedActor actor, UUID riderId) {
        if (actor.role() != Role.RIDER) {
            throw new ApiException(ErrorCode.FORBIDDEN_ROLE);
        }
        if (!actor.userId().equals(riderId)) {
            throw new ApiException(ErrorCode.RIDER_ACCESS_DENIED);
        }
    }
}

package com.deepesh.tomatolive.dispatch.service;

import com.deepesh.tomatolive.common.exception.ApiException;
import com.deepesh.tomatolive.common.exception.ErrorCode;
import com.deepesh.tomatolive.dispatch.config.DispatchProperties;
import com.deepesh.tomatolive.dispatch.entity.DispatchJob;
import com.deepesh.tomatolive.dispatch.entity.RiderOffer;
import com.deepesh.tomatolive.dispatch.repository.DispatchJobRepository;
import com.deepesh.tomatolive.dispatch.repository.OrderAssignmentRepository;
import com.deepesh.tomatolive.dispatch.repository.RiderOfferRepository;
import com.deepesh.tomatolive.order.entity.Order;
import com.deepesh.tomatolive.order.enums.OrderStatus;
import com.deepesh.tomatolive.order.repository.OrderRepository;
import com.deepesh.tomatolive.restaurant.entity.Restaurant;
import com.deepesh.tomatolive.restaurant.repository.RestaurantRepository;
import com.deepesh.tomatolive.rider.entity.RiderProfile;
import com.deepesh.tomatolive.rider.location.RiderLocationStore;
import com.deepesh.tomatolive.rider.repository.RiderProfileRepository;
import com.deepesh.tomatolive.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class DispatchService {

    private final DispatchJobRepository dispatchJobRepository;
    private final OrderRepository orderRepository;
    private final OrderAssignmentRepository orderAssignmentRepository;
    private final RiderOfferRepository riderOfferRepository;
    private final RiderProfileRepository riderProfileRepository;
    private final RestaurantRepository restaurantRepository;
    private final RiderLocationStore riderLocationStore;
    private final RiderOfferService riderOfferService;
    private final UserRepository userRepository;
    private final DispatchProperties properties;
    private final TransactionTemplate transactionTemplate;
    @org.springframework.beans.factory.annotation.Value("${DISPATCH_BATCHING:false}")
    private boolean batching;
    @org.springframework.beans.factory.annotation.Value("${DISPATCH_SURGE:false}")
    private boolean surge;
    @org.springframework.beans.factory.annotation.Value("${DISPATCH_SURGE_THRESHOLD:3}")
    private int surgeThreshold;
    @org.springframework.beans.factory.annotation.Value("${DISPATCH_SURGE_RADIUS_KM:15}")
    private double surgeRadius;
    private final String workerId = UUID.randomUUID().toString();

    public DispatchService(DispatchJobRepository dispatchJobRepository,
                           OrderRepository orderRepository,
                           OrderAssignmentRepository orderAssignmentRepository,
                           RiderOfferRepository riderOfferRepository,
                           RiderProfileRepository riderProfileRepository,
                           RestaurantRepository restaurantRepository,
                           RiderLocationStore riderLocationStore,
                           RiderOfferService riderOfferService,
                           UserRepository userRepository,
                           DispatchProperties properties,
                           PlatformTransactionManager transactionManager) {
        this.dispatchJobRepository = dispatchJobRepository;
        this.orderRepository = orderRepository;
        this.orderAssignmentRepository = orderAssignmentRepository;
        this.riderOfferRepository = riderOfferRepository;
        this.riderProfileRepository = riderProfileRepository;
        this.restaurantRepository = restaurantRepository;
        this.riderLocationStore = riderLocationStore;
        this.riderOfferService = riderOfferService;
        this.userRepository = userRepository;
        this.properties = properties;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    public boolean processNextJob() {
        UUID jobId = transactionTemplate.execute(status -> claimNextJob());
        if (jobId == null) {
            return false;
        }
        transactionTemplate.executeWithoutResult(status -> processClaimedJob(jobId));
        return true;
    }

    private UUID claimNextJob() {
        Instant now = Instant.now();
        Optional<DispatchJob> claimed = dispatchJobRepository.claimNext(
                now, now.minusSeconds(properties.staleJobSeconds()));
        if (claimed.isEmpty()) {
            return null;
        }
        DispatchJob job = claimed.get();
        job.markProcessing(now, workerId);
        dispatchJobRepository.save(job);
        return job.getId();
    }

    private void processClaimedJob(UUID jobId) {
        UUID orderId = dispatchJobRepository.findOrderId(jobId)
                .orElseThrow(() -> new ApiException(ErrorCode.CONFLICT));
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ApiException(ErrorCode.ORDER_NOT_FOUND));
        // Acceptance may have completed the job between claim and order lock.
        DispatchJob job = dispatchJobRepository.lockClaim(jobId, workerId).orElse(null);
        if (job == null) {
            return;
        }
        Instant now = Instant.now();
        var pending = riderOfferService.retainLiveOffer(orderId, now);
        if (pending.isPresent()) {
            job.markRetry(pending.get().getExpiresAt(), null);
            return;
        }
        if (order.getStatus() != OrderStatus.READY
                || orderAssignmentRepository.existsByOrder_Id(orderId)) {
            job.markCompleted();
            dispatchJobRepository.save(job);
            return;
        }

        Restaurant restaurant = restaurantRepository.findById(order.getRestaurantId())
                .orElseThrow(() -> new ApiException(ErrorCode.RESTAURANT_NOT_FOUND));
        List<UUID> nearbyRiderIds = riderLocationStore.findNearby(
                restaurant.getLatitude().doubleValue(),
                restaurant.getLongitude().doubleValue(),
                properties.searchRadiusKm());

        // First try new riders in distance order, then least recently offered.
        var lastOffer = new java.util.HashMap<UUID, Instant>();
        for (var past : riderOfferRepository.findByOrder_IdOrderByOfferedAtDesc(orderId)) {
            lastOffer.putIfAbsent(past.getRider().getId(), past.getOfferedAt());
        }
        var candidates = new java.util.ArrayList<>(nearbyRiderIds);
        candidates.sort(java.util.Comparator.comparing(id -> lastOffer.getOrDefault(id, Instant.MIN)));
        if (reserveFirst(candidates, order, job, now)) return;

        // No fresh, lockable, compatible supply in the base radius. Try one wider ring.
        if (surge && surgeThreshold >= 2 && Double.isFinite(surgeRadius)
                && surgeRadius > properties.searchRadiusKm()
                && dispatchJobRepository.unmetDemand(restaurant.getId(), surgeThreshold) >= surgeThreshold) {
            var checked = new java.util.HashSet<>(candidates);
            var outer = riderLocationStore.findNearby(restaurant.getLatitude().doubleValue(),
                    restaurant.getLongitude().doubleValue(), surgeRadius).stream()
                    .filter(id -> !checked.contains(id))
                    .sorted(java.util.Comparator.comparing(id -> lastOffer.getOrDefault(id, Instant.MIN)))
                    .toList();
            if (reserveFirst(outer, order, job, Instant.now())) return;
        }

        job.markRetry(now.plusSeconds(properties.retryDelaySeconds()), "No eligible rider available");
        dispatchJobRepository.save(job);
    }

    private boolean reserveFirst(List<UUID> candidates, Order order, DispatchJob job, Instant now) {
        for (UUID riderId : candidates) {
            if (!riderLocationStore.isOnline(riderId, now)) {
                continue;
            }
            Optional<RiderProfile> profile = riderProfileRepository.tryLockAvailable(riderId);
            if (profile.isEmpty() || !profile.get().canReserve()) {
                continue;
            }
            RiderProfile riderProfile = profile.get();
            if (batching && !compatible(riderProfile, order)) continue;
            riderProfile.reserve();
            Instant expiresAt = now.plusSeconds(properties.offerTimeoutSeconds());
            RiderOffer offer = new RiderOffer(
                    UUID.randomUUID(), order, userRepository.getReferenceById(riderId), now, expiresAt);
            riderOfferRepository.save(offer);
            riderProfileRepository.save(riderProfile);
            job.markRetry(expiresAt.plusMillis(250), null);
            dispatchJobRepository.save(job);
            return true;
        }

        return false;
    }

    // Called with the rider profile locked. Include pending reservations when planning a pair.
    private boolean compatible(RiderProfile rider, Order next) {
        if (next.getDeliveryLatitude() == null) return true;
        int occupied = rider.getReservedOfferCount() + rider.getActiveOrderCount();
        if (occupied == 0) return true;
        if (occupied != 1) return false;
        if (rider.getReservedOfferCount() == 1) {
            var offers = riderOfferRepository.findByRider_IdAndStatus(rider.getUserId(),
                    com.deepesh.tomatolive.dispatch.enums.RiderOfferStatus.PENDING);
            if (offers.size() != 1) return false;
            var pending = offers.getFirst().getOrder();
            return pending.getDeliveryLatitude() == null || RouteCompatibility.canPair(pending, next);
        }
        var active = orderAssignmentRepository.findByRider_IdAndStatus(rider.getUserId(),
                com.deepesh.tomatolive.dispatch.enums.AssignmentStatus.ACTIVE);
        if (active.size() != 1) return false;
        var first = active.getFirst().getOrder();
        if (first.getDeliveryLatitude() == null) return true;
        return RouteCompatibility.canPair(first, next);
    }
}

package com.deepesh.tomatolive.dispatch;

import com.deepesh.tomatolive.common.enums.Role;
import com.deepesh.tomatolive.common.exception.ApiException;
import com.deepesh.tomatolive.common.exception.ErrorCode;
import com.deepesh.tomatolive.dispatch.enums.AssignmentStatus;
import com.deepesh.tomatolive.dispatch.enums.DispatchJobStatus;
import com.deepesh.tomatolive.dispatch.enums.RiderOfferStatus;
import com.deepesh.tomatolive.dispatch.entity.RiderOffer;
import com.deepesh.tomatolive.dispatch.repository.OrderAssignmentRepository;
import com.deepesh.tomatolive.dispatch.repository.RiderOfferRepository;
import com.deepesh.tomatolive.dispatch.service.DispatchService;
import com.deepesh.tomatolive.dispatch.service.RiderOfferService;
import com.deepesh.tomatolive.order.dto.CreateOrderItemRequest;
import com.deepesh.tomatolive.order.dto.CreateOrderRequest;
import com.deepesh.tomatolive.order.dto.UpdateOrderStatusRequest;
import com.deepesh.tomatolive.order.enums.OrderStatus;
import com.deepesh.tomatolive.order.service.OrderCreationService;
import com.deepesh.tomatolive.restaurant.entity.Restaurant;
import com.deepesh.tomatolive.rider.entity.RiderProfile;
import com.deepesh.tomatolive.rider.location.RiderLocationStore;
import com.deepesh.tomatolive.rider.repository.RiderLocationRepository;
import com.deepesh.tomatolive.rider.repository.RiderProfileRepository;
import com.deepesh.tomatolive.security.AuthenticatedActor;
import com.deepesh.tomatolive.support.PostgresIntegrationTest;
import com.deepesh.tomatolive.support.TestFixtures;
import com.deepesh.tomatolive.user.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@org.springframework.test.context.TestPropertySource(properties = {"DISPATCH_BATCHING=true", "DISPATCH_SURGE=true"})
class DispatchOfferIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private com.deepesh.tomatolive.payment.config.PaymentWebhookProperties webhook;
    private static final BigDecimal RESTAURANT_LAT = new BigDecimal("28.613900");
    private static final BigDecimal RESTAURANT_LNG = new BigDecimal("77.209000");
    private static final AtomicInteger KEY_SEQUENCE = new AtomicInteger();

    @Autowired
    private OrderCreationService orderCreationService;

    @Autowired
    private com.deepesh.tomatolive.tracking.TrackingController tracking;

    @Autowired
    private DispatchService dispatchService;

    @Autowired
    private RiderOfferService riderOfferService;

    @Autowired
    private RiderOfferRepository riderOfferRepository;

    @Autowired
    private OrderAssignmentRepository orderAssignmentRepository;

    @Autowired
    private RiderProfileRepository riderProfileRepository;

    @Autowired
    private RiderLocationRepository riderLocationRepository;

    @Autowired
    private ObjectMapper objectMapper;

    private User customer;
    private User restaurantOwner;
    private Restaurant restaurant;

    @BeforeEach
    void setUp() {
        customer = track(TestFixtures.createUser(userRepository, passwordEncoder, Role.CUSTOMER));
        restaurantOwner = track(TestFixtures.createUser(userRepository, passwordEncoder, Role.RESTAURANT));
        restaurant = track(TestFixtures.createRestaurant(restaurantRepository, restaurantOwner, true));
    }

    @Test
    void supportRestrictsOwnershipAndReportsObservedDispatchFailure() throws Exception {
        UUID id = advanceToReady();
        assertThat(dispatchService.processNextJob()).isTrue();
        User stranger = track(TestFixtures.createUser(userRepository, passwordEncoder, Role.CUSTOMER));
        var body = """
                {"order_id":"%s","question":"Why late?"}
                """.formatted(id);
        mockMvc.perform(post("/api/support/ask").contentType("application/json").content(body)
                .with(httpBasic(stranger.getEmail(), TestFixtures.TEST_PASSWORD))).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/support/ask").contentType("application/json").content(body)
                .with(httpBasic(restaurantOwner.getEmail(), TestFixtures.TEST_PASSWORD))).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/support/ask").contentType("application/json").content(body)
                .with(httpBasic(customer.getEmail(), TestFixtures.TEST_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("FALLBACK"))
                .andExpect(jsonPath("$.facts.status").value("READY"))
                .andExpect(jsonPath("$.facts.paymentStatus").value("SUCCEEDED"))
                .andExpect(jsonPath("$.delayReason").value("NO_RIDER_AVAILABLE"));
    }

    @Test
    void streamsOwnedSnapshotsMovementAndCommittedTransitions() throws Exception {
        User rider = nearRider(1);
        UUID order = advanceToReady();
        String url = "/api/orders/" + order + "/track";
        mockMvc.perform(get(url)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(url).with(httpBasic(rider.getEmail(), TestFixtures.TEST_PASSWORD)))
                .andExpect(status().isForbidden());
        User stranger = track(TestFixtures.createUser(userRepository, passwordEncoder, Role.CUSTOMER));
        mockMvc.perform(get(url).with(httpBasic(stranger.getEmail(), TestFixtures.TEST_PASSWORD)))
                .andExpect(status().isNotFound());
        assertThat(dispatchService.processNextJob()).isTrue();
        acceptOffer(rider, singlePendingOffer().getId()).andExpect(status().isOk());
        var question = """
                {"orderId":"%s","question":"Where is my order?"}
                """;
        mockMvc.perform(post("/api/support/ask").contentType("application/json").content(question.formatted(UUID.randomUUID()))
                .with(httpBasic(customer.getEmail(), TestFixtures.TEST_PASSWORD))).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/support/ask").contentType("application/json").content(question.formatted(order))
                .with(httpBasic(customer.getEmail(), TestFixtures.TEST_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.facts.deliveryEtaSeconds").value(600))
                .andExpect(jsonPath("$.facts.pickupEtaSeconds").value(0));
        var response = mockMvc.perform(get(url).with(httpBasic(customer.getEmail(), TestFixtures.TEST_PASSWORD)))
                .andExpect(status().isOk()).andReturn().getResponse();
        assertThat(response.getContentAsString()).contains("event:snapshot", "READY", "\"pickupEtaSeconds\":0", "\"deliveryEtaSeconds\":600");
        riderLocationStore.update(rider.getId(), new BigDecimal("28.623900"), RESTAURANT_LNG, Instant.now());
        tracking.refresh();
        assertThat(response.getContentAsString()).contains("28.6239", "\"pickupEtaSeconds\":200", "\"deliveryEtaSeconds\":801");
        updateStatus(order, OrderStatus.PICKED_UP, rider.getEmail(), null).andExpect(status().isOk());
        tracking.refresh();
        assertThat(response.getContentAsString()).contains("\"deliveryEtaSeconds\":400");
        riderLocationStore.update(rider.getId(), RESTAURANT_LAT, RESTAURANT_LNG, Instant.now().minusSeconds(120));
        tracking.refresh();
        assertThat(response.getContentAsString()).contains("\"deliveryEtaSeconds\":null");
        updateStatus(order, OrderStatus.DELIVERED, rider.getEmail(), null).andExpect(status().isOk());
        tracking.refresh();
        assertThat(response.getContentAsString()).contains("event:status", "PICKED_UP", "DELIVERED",
                "\"pickupEtaSeconds\":null", "\"deliveryEtaSeconds\":0");
    }

    @Test
    void dispatchesToNearbyOnlineRiderAndAcceptsOffer() throws Exception {
        User rider = nearRider(2);
        UUID orderId = advanceToReady();

        assertThat(dispatchService.processNextJob()).isTrue();
        RiderOffer offer = singlePendingOffer();
        assertThat(offer.getRider().getId()).isEqualTo(rider.getId());
        assertThat(offer.getExpiresAt()).isAfter(Instant.now());
        assertThat(profile(rider.getId()).getReservedOfferCount()).isEqualTo(1);
        assertThat(dispatchJobRepository.findByOrder_Id(orderId).orElseThrow().getStatus())
                .isEqualTo(DispatchJobStatus.RETRY);

        JsonNode offers = riderOffers(rider);
        assertThat(offers.get("offers")).hasSize(1);
        assertThat(offers.get("offers").get(0).get("offer_id").asString()).isEqualTo(offer.getId().toString());
        assertThat(offers.get("offers").get(0).get("order_id").asString()).isEqualTo(orderId.toString());

        acceptOffer(rider, offer.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.offer_id").value(offer.getId().toString()))
                .andExpect(jsonPath("$.order_id").value(orderId.toString()))
                .andExpect(jsonPath("$.rider_id").value(rider.getId().toString()))
                .andExpect(jsonPath("$.status").value("ACCEPTED"));

        assertThat(riderOfferRepository.findById(offer.getId()).orElseThrow().getStatus())
                .isEqualTo(RiderOfferStatus.ACCEPTED);
        assertThat(orderAssignmentRepository.findByOrder_Id(orderId)).isPresent()
                .get().satisfies(assignment -> {
                    assertThat(assignment.getRider().getId()).isEqualTo(rider.getId());
                    assertThat(assignment.getStatus()).isEqualTo(AssignmentStatus.ACTIVE);
                });
        assertThat(profile(rider.getId()).getReservedOfferCount()).isZero();
        assertThat(profile(rider.getId()).getActiveOrderCount()).isEqualTo(1);
        assertThat(dispatchJobRepository.findByOrder_Id(orderId).orElseThrow().getStatus())
                .isEqualTo(DispatchJobStatus.COMPLETED);
        assertThat(riderOffers(rider).get("offers")).isEmpty();

        updateStatus(orderId, OrderStatus.PICKED_UP, rider.getEmail(), null)
                .andExpect(status().isOk());
        updateStatus(orderId, OrderStatus.DELIVERED, rider.getEmail(), null)
                .andExpect(status().isOk());

        assertThat(profile(rider.getId()).getActiveOrderCount()).isZero();
        assertThat(orderAssignmentRepository.findByOrder_Id(orderId).orElseThrow().getStatus())
                .isEqualTo(AssignmentStatus.COMPLETED);
    }

    @Test
    void recoversAbandonedClaimWithoutDuplicatingLiveOffer() throws Exception {
        User nearest = nearRider(2);
        User farther = nearRider(2);
        riderLocationStore.update(farther.getId(), new BigDecimal("28.63"), RESTAURANT_LNG, Instant.now());
        UUID orderId = advanceToReady();
        jdbcTemplate.update("""
                UPDATE dispatch_jobs SET status = 'PROCESSING', locked_by = 'previous-worker',
                    locked_at = now() - interval '5 minutes' WHERE order_id = ?
                """, orderId);
        var worker = new com.deepesh.tomatolive.dispatch.worker.DispatchWorker(dispatchService);
        try (var executor = Executors.newSingleThreadExecutor()) {
            executor.submit(worker::poll).get(15, java.util.concurrent.TimeUnit.SECONDS);
        }
        var first = singlePendingOffer();
        assertThat(first.getRider().getId()).isEqualTo(nearest.getId());
        jdbcTemplate.update("UPDATE dispatch_jobs SET available_at = now() - interval '10 seconds' WHERE order_id = ?", orderId);
        worker.poll();
        assertThat(singlePendingOffer().getId()).isEqualTo(first.getId());
        assertThat(profile(nearest.getId()).getReservedOfferCount()).isOne();
        assertThat(profile(farther.getId()).getReservedOfferCount()).isZero();
    }

    @Test
    void skipsOfflineFullAndDistantRiders() throws Exception {
        User offline = nearRider(2);
        riderLocationStore.update(offline.getId(), RESTAURANT_LAT, RESTAURANT_LNG, Instant.now().minusSeconds(300));
        User full = nearRider(1);
        jdbcTemplate.update("UPDATE rider_profiles SET active_order_count = 1 WHERE user_id = ?", full.getId());
        User distant = track(TestFixtures.createRider(userRepository, passwordEncoder,
                riderProfileRepository, riderLocationRepository, riderLocationStore,
                2, new BigDecimal("0.000000"), new BigDecimal("0.000000")));
        UUID orderId = advanceToReady();

        assertThat(dispatchService.processNextJob()).isTrue();
        var job = dispatchJobRepository.findByOrder_Id(orderId).orElseThrow();
        assertThat(job.getStatus()).isEqualTo(DispatchJobStatus.RETRY);
        assertThat(job.getAvailableAt()).isAfter(Instant.now());
        assertThat(riderOfferRepository.findByOrder_IdAndStatus(orderId, RiderOfferStatus.PENDING)).isEmpty();
        assertThat(dispatchService.processNextJob()).isFalse();
    }

    @Test
    void workerRotatesOffersWithoutPollingAndKeepsHistory() throws Exception {
        User a = nearRider(1);
        User b = nearRider(1);
        riderLocationStore.update(b.getId(), new BigDecimal("28.63"), RESTAURANT_LNG, Instant.now());
        UUID orderId = advanceToReady();
        assertThat(dispatchService.processNextJob()).isTrue();
        assertThat(singlePendingOffer().getRider().getId()).isEqualTo(a.getId());
        for (var next : List.of(b, a)) {
            jdbcTemplate.update("UPDATE rider_offers SET expires_at = now() - interval '10 seconds' WHERE id = ?",
                    singlePendingOffer().getId());
            jdbcTemplate.update("UPDATE dispatch_jobs SET available_at = now() - interval '10 seconds' WHERE order_id = ?", orderId);
            assertThat(dispatchService.processNextJob()).isTrue();
            assertThat(singlePendingOffer().getRider().getId()).isEqualTo(next.getId());
            assertThat(dispatchService.processNextJob()).isFalse();
        }
        assertThat(riderOfferRepository.findByOrder_IdAndStatus(orderId, RiderOfferStatus.EXPIRED)).hasSize(2);
        assertThat(profile(a.getId()).getReservedOfferCount()).isOne();
        assertThat(profile(b.getId()).getReservedOfferCount()).isZero();
    }

    @Test
    void expiresPendingOfferReleasesReservationAndRedispatchesAnotherRider() throws Exception {
        User first = nearRider(1);
        User second = nearRider(1);
        UUID orderId = advanceToReady();

        assertThat(dispatchService.processNextJob()).isTrue();
        RiderOffer expiredOffer = singlePendingOffer();
        UUID expiredRiderId = expiredOffer.getRider().getId();
        assertThat(profile(expiredRiderId).getReservedOfferCount()).isEqualTo(1);

        jdbcTemplate.update("UPDATE rider_offers SET expires_at = ? WHERE id = ?",
                Timestamp.from(Instant.now().minusSeconds(1)), expiredOffer.getId());

        assertThat(riderOffersById(expiredRiderId).get("offers")).isEmpty();
        assertThat(riderOfferRepository.findById(expiredOffer.getId()).orElseThrow().getStatus())
                .isEqualTo(RiderOfferStatus.EXPIRED);
        assertThat(profile(expiredRiderId).getReservedOfferCount()).isZero();

        jdbcTemplate.update("UPDATE dispatch_jobs SET available_at = ? WHERE order_id = ?",
                Timestamp.from(Instant.now().minusSeconds(1)), orderId);
        assertThat(dispatchService.processNextJob()).isTrue();
        RiderOffer nextOffer = singlePendingOffer();
        assertThat(nextOffer.getRider().getId()).isNotEqualTo(expiredRiderId);
        assertThat(nextOffer.getRider().getId()).isIn(first.getId(), second.getId());

        User nextRider = nextOffer.getRider().getId().equals(first.getId()) ? first : second;
        acceptOffer(nextRider, nextOffer.getId()).andExpect(status().isOk());
        assertThat(orderAssignmentRepository.findByOrder_Id(orderId).orElseThrow().getRider().getId())
                .isEqualTo(nextRider.getId());
    }

    @Test
    void rejectsUnauthorizedExpiredAndAlreadyAssignedOffers() throws Exception {
        User rider = nearRider(1);
        UUID orderId = advanceToReady();
        assertThat(dispatchService.processNextJob()).isTrue();
        RiderOffer offer = singlePendingOffer();
        User otherRider = nearRider(1);

        mockMvc.perform(get("/api/riders/{id}/offers", rider.getId())
                        .with(httpBasic(customer.getEmail(), TestFixtures.TEST_PASSWORD)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN_ROLE"));

        mockMvc.perform(get("/api/riders/{id}/offers", rider.getId())
                        .with(httpBasic(otherRider.getEmail(), TestFixtures.TEST_PASSWORD)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("RIDER_ACCESS_DENIED"));

        acceptOffer(otherRider, offer.getId())
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("OFFER_ACCESS_DENIED"));

        acceptOffer(rider, offer.getId()).andExpect(status().isOk());

        acceptOffer(rider, offer.getId())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OFFER_NOT_PENDING"));

        UUID secondOfferId = UUID.randomUUID();
        Instant now = Instant.now();
        jdbcTemplate.update("""
                        INSERT INTO rider_offers
                            (id, order_id, rider_id, status, offered_at, expires_at)
                        VALUES (?, ?, ?, 'PENDING', ?, ?)
                        """,
                secondOfferId, orderId, otherRider.getId(),
                Timestamp.from(now), Timestamp.from(now.plusSeconds(30)));

        acceptOffer(otherRider, secondOfferId)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ORDER_ALREADY_ASSIGNED"));
    }

    @Test
    void expiredDirectAcceptReleasesReservation() throws Exception {
        User rider = nearRider(1);
        advanceToReady();
        assertThat(dispatchService.processNextJob()).isTrue();
        RiderOffer offer = singlePendingOffer();

        jdbcTemplate.update("UPDATE rider_offers SET expires_at = ? WHERE id = ?",
                Timestamp.from(Instant.now().minusSeconds(1)), offer.getId());

        acceptOffer(rider, offer.getId())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OFFER_EXPIRED"));
        assertThat(profile(rider.getId()).getReservedOfferCount()).isZero();
        assertThat(riderOfferRepository.findById(offer.getId()).orElseThrow().getStatus())
                .isEqualTo(RiderOfferStatus.EXPIRED);
    }

    @Test
    void cancellationCancelsPendingOffersAndReleasesReservations() throws Exception {
        User rider = nearRider(1);
        UUID orderId = advanceToReady();
        assertThat(dispatchService.processNextJob()).isTrue();
        RiderOffer offer = singlePendingOffer();

        updateStatus(orderId, OrderStatus.CANCELLED, restaurantOwner.getEmail(), "Kitchen closed")
                .andExpect(status().isOk());

        assertThat(riderOfferRepository.findById(offer.getId()).orElseThrow().getStatus())
                .isEqualTo(RiderOfferStatus.CANCELLED);
        assertThat(profile(rider.getId()).getReservedOfferCount()).isZero();
    }

    @Test
    void simultaneousPollsReleaseMultipleExpiredReservationsOnce() throws Exception {
        User rider = nearRider(2);
        UUID one = advanceToReady();
        UUID two = advanceToReady();
        assertThat(dispatchService.processNextJob()).isTrue();
        assertThat(dispatchService.processNextJob()).isTrue();
        assertThat(profile(rider.getId()).getReservedOfferCount()).isEqualTo(2);
        jdbcTemplate.update("UPDATE rider_offers SET expires_at = now() - interval '10 seconds' WHERE rider_id = ?",
                rider.getId());
        var actor = new AuthenticatedActor(rider.getId(), Role.RIDER);
        java.util.concurrent.Callable<Integer> poll = () -> riderOfferService.getOffers(actor, rider.getId()).offers().size();
        assertThat(race(poll, poll)).containsExactly(0, 0);
        assertThat(profile(rider.getId()).getReservedOfferCount()).isZero();
        for (UUID id : List.of(one, two)) {
            assertThat(riderOfferRepository.findByOrder_IdAndStatus(id, RiderOfferStatus.EXPIRED)).hasSize(1);
        }
    }

    @Test
    void workerSkipsBusyProfileAndReservesNextRider() throws Exception {
        User nearest = nearRider(1);
        User next = nearRider(1);
        riderLocationStore.update(next.getId(), new BigDecimal("28.63"), RESTAURANT_LNG, Instant.now());
        advanceToReady();
        try (var connection = jdbcTemplate.getDataSource().getConnection()) {
            connection.setAutoCommit(false);
            try (var lock = connection.prepareStatement("SELECT user_id FROM rider_profiles WHERE user_id = ? FOR UPDATE")) {
                lock.setObject(1, nearest.getId());
                lock.executeQuery().close();
                var executor = Executors.newSingleThreadExecutor();
                try {
                    assertThat(executor.submit(dispatchService::processNextJob)
                            .get(10, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
                } finally {
                    connection.rollback();
                    executor.shutdownNow();
                }
            }
        }
        assertThat(singlePendingOffer().getRider().getId()).isEqualTo(next.getId());
        assertThat(profile(nearest.getId()).getReservedOfferCount()).isZero();
        assertThat(profile(next.getId()).getReservedOfferCount()).isOne();
    }

    @Test
    void twoOrdersRaceForLastReservationThenReleaseOnce() throws Exception {
        User rider = nearRider(1);
        UUID one = advanceToReady();
        UUID two = advanceToReady();
        race(dispatchService::processNextJob, dispatchService::processNextJob);
        RiderOffer offer = singlePendingOffer();
        UUID winner = offer.getOrder().getId();
        assertThat(winner).isIn(one, two);
        assertThat(profile(rider.getId()).getReservedOfferCount()).isOne();
        acceptOffer(rider, offer.getId()).andExpect(status().isOk());
        assertThat(orderAssignmentRepository.countByRider_IdAndStatus(rider.getId(), AssignmentStatus.ACTIVE)).isOne();
        assertThat(profile(rider.getId()).getActiveOrderCount()).isOne();
        User stranger = nearRider(1);
        updateStatus(winner, OrderStatus.PICKED_UP, stranger.getEmail(), null).andExpect(status().isNotFound());
        updateStatus(winner, OrderStatus.PICKED_UP, rider.getEmail(), null).andExpect(status().isOk());
        java.util.concurrent.Callable<Integer> deliver = () -> updateStatus(winner, OrderStatus.DELIVERED,
                rider.getEmail(), null).andReturn().getResponse().getStatus();
        assertThat(race(deliver, deliver)).containsExactlyInAnyOrder(200, 409);
        assertThat(profile(rider.getId()).getActiveOrderCount()).isZero();
        assertThat(orderAssignmentRepository.findByOrder_Id(winner).orElseThrow().getStatus())
                .isEqualTo(AssignmentStatus.COMPLETED);
    }

    @Test
    void lateAcceptanceRacesReassignmentAndCannotStealOrder() throws Exception {
        User a = nearRider(1);
        UUID order = advanceToReady();
        assertThat(dispatchService.processNextJob()).isTrue();
        UUID old = singlePendingOffer().getId();
        User b = nearRider(1);
        jdbcTemplate.update("UPDATE rider_offers SET expires_at = now() - interval '10 seconds' WHERE id = ?", old);
        jdbcTemplate.update("UPDATE dispatch_jobs SET available_at = now() - interval '10 seconds' WHERE order_id = ?", order);
        race(() -> acceptOffer(a, old).andExpect(status().isConflict()).andReturn(),
                () -> { assertThat(dispatchService.processNextJob()).isTrue(); return true; });
        UUID current = singlePendingOffer().getId();
        assertThat(race(() -> acceptOffer(a, old).andReturn().getResponse().getStatus(),
                () -> acceptOffer(b, current).andReturn().getResponse().getStatus()))
                .containsExactly(409, 200);
        assertThat(orderAssignmentRepository.findByOrder_Id(order).orElseThrow().getRider().getId()).isEqualTo(b.getId());
        assertThat(profile(a.getId()).getReservedOfferCount()).isZero();
        assertThat(profile(a.getId()).getActiveOrderCount()).isZero();
        assertThat(profile(b.getId()).getActiveOrderCount()).isOne();
    }

    private <T> List<T> race(java.util.concurrent.Callable<T> first, java.util.concurrent.Callable<T> second)
            throws Exception {
        var gate = new java.util.concurrent.CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(() -> { gate.await(); return first.call(); });
            var b = pool.submit(() -> { gate.await(); return second.call(); });
            return List.of(a.get(20, java.util.concurrent.TimeUnit.SECONDS),
                    b.get(20, java.util.concurrent.TimeUnit.SECONDS));
        }
    }

    @Test
    void serializesConcurrentAcceptsOfSameOffer() throws Exception {
        User rider = nearRider(1);
        advanceToReady();
        assertThat(dispatchService.processNextJob()).isTrue();
        RiderOffer offer = singlePendingOffer();
        AuthenticatedActor actor = new AuthenticatedActor(rider.getId(), Role.RIDER);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<String>> results = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                results.add(executor.submit(() -> {
                    start.await();
                    try {
                        riderOfferService.acceptOffer(actor, rider.getId(), offer.getId());
                        return "ACCEPTED";
                    } catch (ApiException ex) {
                        return ex.getErrorCode().name();
                    }
                }));
            }
            start.countDown();
            List<String> outcomes = new ArrayList<>();
            for (Future<String> result : results) {
                outcomes.add(result.get());
            }
            assertThat(outcomes).containsExactlyInAnyOrder("ACCEPTED", ErrorCode.OFFER_NOT_PENDING.name());
        } finally {
            executor.shutdownNow();
        }

        assertThat(riderOfferRepository.findById(offer.getId()).orElseThrow().getStatus())
                .isEqualTo(RiderOfferStatus.ACCEPTED);
        assertThat(profile(rider.getId()).getActiveOrderCount()).isEqualTo(1);
        assertThat(profile(rider.getId()).getReservedOfferCount()).isZero();
    }

    private User nearRider(int capacity) {
        return track(TestFixtures.createRider(userRepository, passwordEncoder,
                riderProfileRepository, riderLocationRepository, riderLocationStore,
                capacity, RESTAURANT_LAT, RESTAURANT_LNG));
    }

    private RiderProfile profile(UUID riderId) {
        return riderProfileRepository.findById(riderId).orElseThrow();
    }

    private RiderOffer singlePendingOffer() {
        List<RiderOffer> offers = riderOfferRepository.findByOrder_Customer_IdAndStatus(
                customer.getId(), RiderOfferStatus.PENDING);
        assertThat(offers).hasSize(1);
        return offers.get(0);
    }

    @Test
    void compatibleRouteUsesSecondSlotAndReleasesOnlyDeliveredOrder() throws Exception {
        User rider = nearRider(2);
        UUID first = advanceToReady();
        assertThat(dispatchService.processNextJob()).isTrue();
        acceptOffer(rider, singlePendingOffer().getId()).andExpect(status().isOk());
        advanceToReady("28.645000");
        assertThat(dispatchService.processNextJob()).isTrue();
        acceptOffer(rider, singlePendingOffer().getId()).andExpect(status().isOk());
        assertThat(profile(rider.getId()).getActiveOrderCount()).isEqualTo(2);
        updateStatus(first, OrderStatus.PICKED_UP, rider.getEmail(), null).andExpect(status().isOk());
        updateStatus(first, OrderStatus.DELIVERED, rider.getEmail(), null).andExpect(status().isOk());
        assertThat(profile(rider.getId()).getActiveOrderCount()).isOne();
    }

    @Test
    void concurrentCompatibleJobsShareOnlyTwoSlots() throws Exception {
        User rider = nearRider(2);
        UUID one = advanceToReady();
        UUID two = advanceToReady("28.645000");
        race(dispatchService::processNextJob, dispatchService::processNextJob);
        // SKIP LOCKED can postpone one job. Make that retry immediately eligible.
        if (profile(rider.getId()).getReservedOfferCount() == 1) {
            assertThat(jdbcTemplate.update("""
                    UPDATE dispatch_jobs SET available_at = now() - interval '1 minute'
                    WHERE order_id IN (?,?) AND status = 'RETRY' AND last_error IS NOT NULL
                    """, one, two)).isOne();
            assertThat(dispatchService.processNextJob()).isTrue();
        }
        assertThat(profile(rider.getId()).getReservedOfferCount()).isEqualTo(2);
        advanceToReady();
        assertThat(dispatchService.processNextJob()).isTrue();
        assertThat(profile(rider.getId()).getReservedOfferCount()).isEqualTo(2);
    }

    @Test
    void refusesOppositeDirectionEvenWithFreeSlot() throws Exception {
        User rider = nearRider(2);
        advanceToReady();
        assertThat(dispatchService.processNextJob()).isTrue();
        acceptOffer(rider, singlePendingOffer().getId()).andExpect(status().isOk());
        advanceToReady("28.583900");
        assertThat(dispatchService.processNextJob()).isTrue();
        assertThat(profile(rider.getId()).getReservedOfferCount()).isZero();
    }

    @Test
    void onlyExpandsForUncoveredDemandAndStillChecksPresence() throws Exception {
        User rider = nearRider(1);
        var outer = new BigDecimal("28.723900");
        riderLocationStore.update(rider.getId(), outer, RESTAURANT_LNG, Instant.now());
        advanceToReady();
        assertThat(dispatchService.processNextJob()).isTrue();
        assertThat(profile(rider.getId()).getReservedOfferCount()).isZero();
        advanceToReady();
        advanceToReady();
        riderLocationStore.update(rider.getId(), outer, RESTAURANT_LNG, Instant.now().minusSeconds(120));
        assertThat(dispatchService.processNextJob()).isTrue();
        assertThat(profile(rider.getId()).getReservedOfferCount()).isZero();
        riderLocationStore.update(rider.getId(), outer, RESTAURANT_LNG, Instant.now());
        assertThat(dispatchService.processNextJob()).isTrue();
        assertThat(singlePendingOffer().getRider().getId()).isEqualTo(rider.getId());
    }

    private UUID advanceToReady() throws Exception {
        return advanceToReady("28.643900");
    }

    private UUID advanceToReady(String latitude) throws Exception {
        UUID orderId = orderCreationService.createOrder(
                new AuthenticatedActor(customer.getId(), Role.CUSTOMER),
                "dispatch-key-" + KEY_SEQUENCE.incrementAndGet(),
                new CreateOrderRequest(restaurant.getId(), List.of(
                        new CreateOrderItemRequest("Dosa", 1, new BigDecimal("99.00"))),
                        new BigDecimal(latitude), RESTAURANT_LNG)
        ).response().id();
        sendSuccessfulPaymentWebhook(orderId, new BigDecimal("99.00"));
        updateStatus(orderId, OrderStatus.ACCEPTED, restaurantOwner.getEmail(), null)
                .andExpect(status().isOk());
        updateStatus(orderId, OrderStatus.READY, restaurantOwner.getEmail(), null)
                .andExpect(status().isOk());
        return orderId;
    }

    private void sendSuccessfulPaymentWebhook(UUID orderId, BigDecimal amount) throws Exception {
        String payload = """
                {"id":"evt-%s","type":"payment.succeeded","data":{"order_id":"%s","amount":%s}}
                """.formatted(UUID.randomUUID(), orderId, amount.toPlainString()).trim();
        long timestamp = Instant.now().getEpochSecond();
        mockMvc.perform(post("/api/payments/webhook")
                        .header("X-Signature", "t=" + timestamp + ",v1=" + hmac(timestamp, payload))
                        .contentType("application/json")
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"));
    }

    private String hmac(long timestamp, String payload) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(webhook.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal((timestamp + "." + payload).getBytes(StandardCharsets.UTF_8)));
    }

    private JsonNode riderOffers(User rider) throws Exception {
        return riderOffersById(rider.getId());
    }

    private JsonNode riderOffersById(UUID riderId) throws Exception {
        String body = mockMvc.perform(get("/api/riders/{id}/offers", riderId)
                        .with(httpBasic(emailForRider(riderId), TestFixtures.TEST_PASSWORD)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body);
    }

    private String emailForRider(UUID riderId) {
        return userRepository.findById(riderId).orElseThrow().getEmail();
    }

    private org.springframework.test.web.servlet.ResultActions acceptOffer(User rider, UUID offerId) throws Exception {
        return mockMvc.perform(post("/api/riders/{id}/offers/{offerId}/accept", rider.getId(), offerId)
                .with(httpBasic(rider.getEmail(), TestFixtures.TEST_PASSWORD)));
    }

    private org.springframework.test.web.servlet.ResultActions updateStatus(
            UUID orderId, OrderStatus status, String email, String reason) throws Exception {
        String body = objectMapper.writeValueAsString(new UpdateOrderStatusRequest(status, reason));
        return mockMvc.perform(post("/api/orders/{id}/status", orderId)
                .with(httpBasic(email, TestFixtures.TEST_PASSWORD))
                .contentType("application/json")
                .content(body));
    }
}

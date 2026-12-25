package com.deepesh.tomatolive.rider;

import com.deepesh.tomatolive.rider.entity.RiderLocation;
import com.deepesh.tomatolive.rider.location.RiderLocationSnapshot;
import com.deepesh.tomatolive.rider.repository.RiderLocationRepository;
import com.deepesh.tomatolive.support.PostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "app.eval.enabled=true")
class RiderLocationIntegrationTest extends PostgresIntegrationTest {

    private static final String EVAL_BODY = """
            {
              "riders": 2,
              "restaurants": 1,
              "customers": 1,
              "near": {"lat": 28.6139, "lng": 77.2090},
              "rider_capacity": 2
            }
            """;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RiderLocationRepository riderLocationRepository;

    @Test
    void updatesOwnLocationInPostgresRedisGeoAndPresence() throws Exception {
        JsonNode actors = createActors();
        UUID riderId = UUID.fromString(actors.get("riders").get(0).get("id").asText());
        String token = actors.get("riders").get(0).get("token").asText();

        assertThat(riderLocationStore.isOnline(riderId, Instant.now())).isTrue();
        assertThat(riderLocationStore.findNearby(28.6139, 77.2090, 0.5)).contains(riderId);

        jdbcTemplate.update("UPDATE rider_locations SET recorded_at = now() - interval '2 minutes' WHERE user_id = ?", riderId);
        Instant before = Instant.now();
        mockMvc.perform(post("/api/riders/{id}/location", riderId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"latitude": 28.620123, "longitude": 77.215456}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.riderId").value(riderId.toString()))
                .andExpect(jsonPath("$.latitude").value(28.620123))
                .andExpect(jsonPath("$.longitude").value(77.215456))
                .andExpect(jsonPath("$.recordedAt").isString());
        Instant after = Instant.now();

        RiderLocation persisted = riderLocationRepository.findById(riderId).orElseThrow();
        assertThat(persisted.getLatitude()).isEqualByComparingTo("28.620123");
        assertThat(persisted.getLongitude()).isEqualByComparingTo("77.215456");
        assertThat(persisted.getRecordedAt()).isBetween(before.minusSeconds(1), after.plusSeconds(1));

        RiderLocationSnapshot snapshot = riderLocationStore.findLatest(riderId).orElseThrow();
        assertThat(snapshot.riderId()).isEqualTo(riderId.toString());
        assertThat(snapshot.latitude()).isEqualByComparingTo("28.620123");
        assertThat(snapshot.longitude()).isEqualByComparingTo("77.215456");
        assertThat(snapshot.recordedAt()).isBetween(before.minusSeconds(1), after.plusSeconds(1));
        assertThat(riderLocationStore.isOnline(riderId, Instant.now())).isTrue();
        assertThat(riderLocationStore.findNearby(28.620123, 77.215456, 0.5)).contains(riderId);

        mockMvc.perform(post("/api/riders/{id}/location", riderId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"latitude": 28.63, "longitude": 77.22}
                                """))
                .andExpect(status().isOk());
        assertThat(riderLocationStore.findLatest(riderId).orElseThrow().latitude()).isEqualByComparingTo("28.63");
        assertThat(riderLocationRepository.findById(riderId).orElseThrow().getRecordedAt())
                .isEqualTo(persisted.getRecordedAt());
    }

    @Test
    void rejectsUpdatingAnotherRidersLocation() throws Exception {
        JsonNode actors = createActors();
        UUID otherRiderId = UUID.fromString(actors.get("riders").get(1).get("id").asText());
        String token = actors.get("riders").get(0).get("token").asText();

        mockMvc.perform(post("/api/riders/{id}/location", otherRiderId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"latitude": 28.62, "longitude": 77.21}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("RIDER_ACCESS_DENIED"));
    }

    @Test
    void rejectsNonRiderRole() throws Exception {
        JsonNode actors = createActors();
        UUID riderId = UUID.fromString(actors.get("riders").get(0).get("id").asText());
        String customerToken = actors.get("customers").get(0).get("token").asText();

        mockMvc.perform(post("/api/riders/{id}/location", riderId)
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"latitude": 28.62, "longitude": 77.21}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN_ROLE"));
    }

    @Test
    void rejectsInvalidCoordinatesAndClientSuppliedTimestamp() throws Exception {
        JsonNode actors = createActors();
        UUID riderId = UUID.fromString(actors.get("riders").get(0).get("id").asText());
        String token = actors.get("riders").get(0).get("token").asText();

        for (String body : new String[]{
                """
                {"latitude": 86, "longitude": 77.21}
                """,
                """
                {"latitude": 90.000001, "longitude": 77.21}
                """,
                """
                {"latitude": 28.62, "longitude": -180.000001}
                """,
                """
                {"latitude": 28.62}
                """,
                """
                {"latitude": 28.62, "longitude": 77.21, "recorded_at": "2020-01-01T00:00:00Z"}
                """
        }) {
            mockMvc.perform(post("/api/riders/{id}/location", riderId)
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void ordersByDistanceLimitsRadiusAndRestoresPresenceAfterPing() throws Exception {
        JsonNode riders = createActors().get("riders");
        UUID close = UUID.fromString(riders.get(0).get("id").asText());
        UUID far = UUID.fromString(riders.get(1).get("id").asText());
        Instant now = Instant.now();
        var lng = java.math.BigDecimal.valueOf(77.21);
        riderLocationStore.update(far, java.math.BigDecimal.valueOf(28.62), lng, now);
        riderLocationStore.update(close, java.math.BigDecimal.valueOf(28.611), lng, now.minusSeconds(60));
        assertThat(riderLocationStore.findNearby(28.61, 77.21, 2)).containsSubsequence(close, far);
        assertThat(riderLocationStore.findNearby(28.61, 77.21, 0.5)).contains(close).doesNotContain(far);
        assertThat(riderLocationStore.isOnline(close, now)).isFalse();
        riderLocationStore.update(close, java.math.BigDecimal.valueOf(28.611), lng, now);
        assertThat(riderLocationStore.isOnline(close, now)).isTrue();
    }

    @Test
    void marksRiderOfflineAfterSixtySecondsWithoutValidPing() throws Exception {
        JsonNode actors = createActors();
        UUID riderId = UUID.fromString(actors.get("riders").get(0).get("id").asText());

        riderLocationStore.update(riderId, java.math.BigDecimal.valueOf(28.6139),
                java.math.BigDecimal.valueOf(77.2090), Instant.now().minusSeconds(120));
        assertThat(riderLocationStore.isOnline(riderId, Instant.now())).isFalse();
    }

    private JsonNode createActors() throws Exception {
        String content = mockMvc.perform(post("/api/eval/actors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(EVAL_BODY))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode response = objectMapper.readTree(content);
        for (JsonNode rider : response.get("riders")) {
            createdUserIds.add(UUID.fromString(rider.get("id").asText()));
        }
        for (JsonNode customer : response.get("customers")) {
            createdUserIds.add(UUID.fromString(customer.get("id").asText()));
        }
        for (JsonNode restaurant : response.get("restaurants")) {
            UUID restaurantId = UUID.fromString(restaurant.get("id").asText());
            createdRestaurantIds.add(restaurantId);
            createdUserIds.add(jdbcTemplate.queryForObject(
                    "SELECT owner_user_id FROM restaurants WHERE id = ?", UUID.class, restaurantId));
        }
        return response;
    }
}

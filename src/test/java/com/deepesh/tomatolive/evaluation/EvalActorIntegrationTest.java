package com.deepesh.tomatolive.evaluation;

import com.deepesh.tomatolive.common.enums.Role;
import com.deepesh.tomatolive.restaurant.entity.Restaurant;
import com.deepesh.tomatolive.rider.repository.RiderLocationRepository;
import com.deepesh.tomatolive.rider.repository.RiderProfileRepository;
import com.deepesh.tomatolive.support.PostgresIntegrationTest;
import com.deepesh.tomatolive.user.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "app.eval.enabled=true")
class EvalActorIntegrationTest extends PostgresIntegrationTest {

    private static final String REQUEST_BODY = """
            {
              "riders": 2,
              "restaurants": 1,
              "customers": 1,
              "near": {"lat": 26.85, "lng": 80.95},
              "rider_capacity": 2
            }
            """;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Autowired
    private RiderProfileRepository riderProfileRepository;

    @Autowired
    private RiderLocationRepository riderLocationRepository;

    @Test
    void createsRealActorsAndOrdersWithIssuedBearerToken() throws Exception {
        JsonNode response = createActors(REQUEST_BODY);
        trackResponse(response);

        assertThat(response.get("riders")).hasSize(2);
        assertThat(response.get("restaurants")).hasSize(1);
        assertThat(response.get("customers")).hasSize(1);

        for (JsonNode rider : response.get("riders")) {
            UUID riderId = UUID.fromString(rider.get("id").asText());
            String token = rider.get("token").asText();
            assertThat(rider.get("capacity").asInt()).isEqualTo(2);
            assertThat(jwtDecoder.decode(token).getSubject()).isEqualTo(riderId.toString());

            User user = userRepository.findById(riderId).orElseThrow();
            assertThat(user.getRole()).isEqualTo(Role.RIDER);
            assertThat(user.getPasswordHash()).startsWith("$2");
            assertThat(riderProfileRepository.findById(riderId).orElseThrow().getCapacity()).isEqualTo(2);
            assertThat(riderLocationRepository.findById(riderId).orElseThrow().getLatitude())
                    .isEqualByComparingTo("26.850000");
            assertThat(riderLocationRepository.findById(riderId).orElseThrow().getLongitude())
                    .isEqualByComparingTo("80.950000");
        }

        JsonNode restaurantActor = response.get("restaurants").get(0);
        UUID restaurantId = UUID.fromString(restaurantActor.get("id").asText());
        String restaurantToken = restaurantActor.get("token").asText();
        Restaurant restaurant = restaurantRepository.findById(restaurantId).orElseThrow();
        assertThat(restaurant.isActive()).isTrue();
        assertThat(restaurant.getLatitude()).isEqualByComparingTo("26.850000");
        assertThat(restaurant.getLongitude()).isEqualByComparingTo("80.950000");
        UUID ownerId = jdbcTemplate.queryForObject(
                "SELECT owner_user_id FROM restaurants WHERE id = ?", UUID.class, restaurantId);
        assertThat(userRepository.findById(ownerId).orElseThrow().getRole()).isEqualTo(Role.RESTAURANT);
        assertThat(jwtDecoder.decode(restaurantToken).getSubject()).isEqualTo(ownerId.toString());

        JsonNode customerActor = response.get("customers").get(0);
        UUID customerId = UUID.fromString(customerActor.get("id").asText());
        String customerToken = customerActor.get("token").asText();
        assertThat(jwtDecoder.decode(customerToken).getSubject()).isEqualTo(customerId.toString());
        assertThat(userRepository.findById(customerId).orElseThrow().getRole()).isEqualTo(Role.CUSTOMER);

        String orderBody = orderBodyFor(restaurantId);
        String idempotencyKey = "eval-order-" + UUID.randomUUID();

        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", idempotencyKey)
                        .content(orderBody))
                .andExpect(status().isUnauthorized());

        String firstOrderId = objectMapper.readTree(mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + customerToken)
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isString())
                .andReturn().getResponse().getContentAsString()).get("id").asString();

        mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + customerToken)
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(firstOrderId));
    }

    @Test
    void generatesUniqueActorsAcrossRepeatedCalls() throws Exception {
        JsonNode first = createActors(REQUEST_BODY);
        trackResponse(first);
        JsonNode second = createActors(REQUEST_BODY);
        trackResponse(second);

        assertThat(collectIds(first)).doesNotContainAnyElementsOf(collectIds(second));
        assertThat(userRepository.findAll()).noneMatch(user -> user.getRole() == Role.ADMIN);
    }

    @Test
    void supportsHundredRiderScenario() throws Exception {
        String body = """
                {
                  "riders": 100,
                  "restaurants": 5,
                  "customers": 10,
                  "near": {"lat": 26.85, "lng": 80.95},
                  "rider_capacity": 2
                }
                """;
        JsonNode response = createActors(body);
        trackResponse(response);

        assertThat(response.get("riders")).hasSize(100);
        assertThat(response.get("restaurants")).hasSize(5);
        assertThat(response.get("customers")).hasSize(10);
        assertThat(collectIds(response)).hasSize(115);

        for (JsonNode rider : response.get("riders")) {
            assertThat(rider.get("capacity").asInt()).isEqualTo(2);
            UUID riderId = UUID.fromString(rider.get("id").asText());
            assertThat(jwtDecoder.decode(rider.get("token").asText()).getSubject())
                    .isEqualTo(riderId.toString());
            assertThat(riderProfileRepository.findById(riderId).orElseThrow().getCapacity()).isEqualTo(2);
            assertThat(riderLocationRepository.findById(riderId)).isPresent();
        }
    }

    @Test
    void rejectsInvalidCountsCoordinatesCapacityAndRoleEscalation() throws Exception {
        List<String> invalidBodies = List.of(
                """
                {"riders":-1,"restaurants":1,"customers":1,"near":{"lat":26.85,"lng":80.95},"rider_capacity":2}
                """,
                """
                {"riders":201,"restaurants":1,"customers":1,"near":{"lat":26.85,"lng":80.95},"rider_capacity":2}
                """,
                """
                {"riders":1,"restaurants":1,"customers":1,"near":{"lat":90.000001,"lng":80.95},"rider_capacity":2}
                """,
                """
                {"riders":1,"restaurants":1,"customers":1,"near":{"lat":26.85,"lng":-180.000001},"rider_capacity":2}
                """,
                """
                {"riders":1,"restaurants":1,"customers":1,"rider_capacity":2}
                """,
                """
                {"riders":1,"restaurants":1,"customers":1,"near":{"lat":26.85,"lng":80.95},"rider_capacity":0}
                """,
                """
                {"riders":1,"restaurants":1,"customers":1,"near":{"lat":26.85,"lng":80.95},"rider_capacity":21}
                """,
                """
                {"riders":1,"restaurants":1,"customers":1,"near":{"lat":26.85,"lng":80.95},"rider_capacity":2,"role":"ADMIN"}
                """
        );

        for (String body : invalidBodies) {
            mockMvc.perform(post("/api/eval/actors")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest());
        }
        assertThat(userRepository.findAll()).noneMatch(user -> user.getRole() == Role.ADMIN);
    }

    private JsonNode createActors(String body) throws Exception {
        String content = mockMvc.perform(post("/api/eval/actors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(content);
    }

    private void trackResponse(JsonNode response) {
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
    }

    private List<String> collectIds(JsonNode response) {
        Set<String> ids = new HashSet<>();
        response.get("riders").forEach(node -> ids.add(node.get("id").asText()));
        response.get("restaurants").forEach(node -> ids.add(node.get("id").asText()));
        response.get("customers").forEach(node -> ids.add(node.get("id").asText()));
        return List.copyOf(ids);
    }

    private String orderBodyFor(UUID restaurantId) {
        return """
                {
                  "restaurantId": "%s",
                  "items": [
                    {"itemName": "Margherita Pizza", "quantity": 2, "unitPrice": 25.00}
                  ]
                }
                """.formatted(restaurantId);
    }
}

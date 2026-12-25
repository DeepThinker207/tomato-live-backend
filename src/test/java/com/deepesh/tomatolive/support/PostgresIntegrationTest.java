package com.deepesh.tomatolive.support;

import com.deepesh.tomatolive.dispatch.repository.DispatchJobRepository;
import com.deepesh.tomatolive.order.repository.IdempotencyRecordRepository;
import com.deepesh.tomatolive.order.repository.OrderItemRepository;
import com.deepesh.tomatolive.order.repository.OrderRepository;
import com.deepesh.tomatolive.order.repository.OrderStatusHistoryRepository;
import com.deepesh.tomatolive.rider.location.RiderLocationStore;
import com.deepesh.tomatolive.restaurant.entity.Restaurant;
import com.deepesh.tomatolive.restaurant.repository.RestaurantRepository;
import com.deepesh.tomatolive.user.entity.User;
import com.deepesh.tomatolive.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "app.payment.webhook.secret=test_payment_webhook_secret",
        "app.dispatch.worker-enabled=false", "AI_CHAT_URL="
})
public abstract class PostgresIntegrationTest {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected UserRepository userRepository;

    @Autowired
    protected RestaurantRepository restaurantRepository;

    @Autowired
    protected OrderRepository orderRepository;

    @Autowired
    protected OrderItemRepository orderItemRepository;

    @Autowired
    protected IdempotencyRecordRepository idempotencyRecordRepository;

    @Autowired
    protected OrderStatusHistoryRepository orderStatusHistoryRepository;

    @Autowired
    protected DispatchJobRepository dispatchJobRepository;

    @Autowired
    protected PasswordEncoder passwordEncoder;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected RiderLocationStore riderLocationStore;

    protected final List<UUID> createdUserIds = new ArrayList<>();
    protected final List<UUID> createdRestaurantIds = new ArrayList<>();

    protected User track(User user) {
        createdUserIds.add(user.getId());
        return user;
    }

    protected Restaurant track(Restaurant restaurant) {
        createdRestaurantIds.add(restaurant.getId());
        return restaurant;
    }

    @AfterEach
    void cleanUpTestData() {
        UUID[] users = createdUserIds.toArray(UUID[]::new);
        UUID[] restaurants = createdRestaurantIds.toArray(UUID[]::new);

        if (users.length > 0) {
            jdbcTemplate.update("DELETE FROM payment_webhook_events WHERE order_id IN "
                    + "(SELECT id FROM orders WHERE customer_id = ANY(?))", (Object) users);
            jdbcTemplate.update("DELETE FROM idempotency_records WHERE customer_id = ANY(?)",
                    (Object) users);
            jdbcTemplate.update("DELETE FROM order_status_history WHERE changed_by = ANY(?)",
                    (Object) users);
            jdbcTemplate.update("DELETE FROM order_status_history WHERE order_id IN "
                    + "(SELECT id FROM orders WHERE customer_id = ANY(?))", (Object) users);
            jdbcTemplate.update("DELETE FROM order_items WHERE order_id IN "
                    + "(SELECT id FROM orders WHERE customer_id = ANY(?))", (Object) users);
            jdbcTemplate.update("DELETE FROM dispatch_jobs WHERE order_id IN "
                    + "(SELECT id FROM orders WHERE customer_id = ANY(?))", (Object) users);
            jdbcTemplate.update("DELETE FROM order_assignments WHERE order_id IN "
                    + "(SELECT id FROM orders WHERE customer_id = ANY(?))", (Object) users);
            jdbcTemplate.update("DELETE FROM rider_offers WHERE order_id IN "
                    + "(SELECT id FROM orders WHERE customer_id = ANY(?))", (Object) users);
            jdbcTemplate.update("DELETE FROM orders WHERE customer_id = ANY(?)", (Object) users);
        }
        if (restaurants.length > 0) {
            jdbcTemplate.update("DELETE FROM restaurants WHERE id = ANY(?)", (Object) restaurants);
        }
        if (users.length > 0) {
            for (UUID userId : users) {
                riderLocationStore.remove(userId);
            }
            jdbcTemplate.update("DELETE FROM rider_locations WHERE user_id = ANY(?)", (Object) users);
            jdbcTemplate.update("DELETE FROM rider_profiles WHERE user_id = ANY(?)", (Object) users);
            jdbcTemplate.update("DELETE FROM restaurants WHERE owner_user_id = ANY(?)", (Object) users);
            jdbcTemplate.update("DELETE FROM users WHERE id = ANY(?)", (Object) users);
        }

        createdUserIds.clear();
        createdRestaurantIds.clear();
    }
}

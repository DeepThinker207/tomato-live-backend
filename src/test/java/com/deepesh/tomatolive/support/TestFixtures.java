package com.deepesh.tomatolive.support;

import com.deepesh.tomatolive.common.enums.Role;
import com.deepesh.tomatolive.rider.entity.RiderLocation;
import com.deepesh.tomatolive.rider.entity.RiderProfile;
import com.deepesh.tomatolive.rider.location.RiderLocationStore;
import com.deepesh.tomatolive.rider.repository.RiderLocationRepository;
import com.deepesh.tomatolive.rider.repository.RiderProfileRepository;
import com.deepesh.tomatolive.restaurant.entity.Restaurant;
import com.deepesh.tomatolive.restaurant.repository.RestaurantRepository;
import com.deepesh.tomatolive.user.entity.User;
import com.deepesh.tomatolive.user.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class TestFixtures {

    public static final String TEST_PASSWORD = "test-password";

    private TestFixtures() {
    }

    public static User createUser(UserRepository userRepository, PasswordEncoder passwordEncoder, Role role) {
        UUID id = UUID.randomUUID();
        return userRepository.save(new User(
                id,
                role.name() + " Test User",
                "test-" + id + "@example.com",
                passwordEncoder.encode(TEST_PASSWORD),
                role
        ));
    }

    public static Restaurant createRestaurant(RestaurantRepository restaurantRepository,
                                              User owner, boolean active) {
        UUID id = UUID.randomUUID();
        return restaurantRepository.save(new Restaurant(
                id,
                owner,
                "Test Restaurant " + id,
                "123 Test Street",
                new BigDecimal("28.613900"),
                new BigDecimal("77.209000"),
                active
        ));
    }

    public static User createRider(UserRepository userRepository,
                                   PasswordEncoder passwordEncoder,
                                   RiderProfileRepository riderProfileRepository,
                                   RiderLocationRepository riderLocationRepository,
                                   RiderLocationStore riderLocationStore,
                                   int capacity,
                                   BigDecimal latitude,
                                   BigDecimal longitude) {
        User rider = createUser(userRepository, passwordEncoder, Role.RIDER);
        riderProfileRepository.save(new RiderProfile(rider.getId(), capacity));
        Instant now = Instant.now();
        riderLocationRepository.save(new RiderLocation(rider.getId(), latitude, longitude, now));
        riderLocationStore.update(rider.getId(), latitude, longitude, now);
        return rider;
    }
}

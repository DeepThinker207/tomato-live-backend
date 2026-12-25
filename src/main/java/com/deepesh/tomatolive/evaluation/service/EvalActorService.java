package com.deepesh.tomatolive.evaluation.service;

import com.deepesh.tomatolive.common.enums.Role;
import com.deepesh.tomatolive.common.exception.ApiException;
import com.deepesh.tomatolive.common.exception.ErrorCode;
import com.deepesh.tomatolive.evaluation.dto.EvalActorsRequest;
import com.deepesh.tomatolive.evaluation.dto.EvalActorsResponse;
import com.deepesh.tomatolive.restaurant.entity.Restaurant;
import com.deepesh.tomatolive.restaurant.repository.RestaurantRepository;
import com.deepesh.tomatolive.rider.entity.RiderLocation;
import com.deepesh.tomatolive.rider.entity.RiderProfile;
import com.deepesh.tomatolive.rider.location.RiderLocationStore;
import com.deepesh.tomatolive.rider.repository.RiderLocationRepository;
import com.deepesh.tomatolive.rider.repository.RiderProfileRepository;
import com.deepesh.tomatolive.security.ActorTokenService;
import com.deepesh.tomatolive.user.entity.User;
import com.deepesh.tomatolive.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class EvalActorService {

    private final boolean evalEnabled;
    private final UserRepository userRepository;
    private final RestaurantRepository restaurantRepository;
    private final RiderProfileRepository riderProfileRepository;
    private final RiderLocationRepository riderLocationRepository;
    private final RiderLocationStore riderLocationStore;
    private final PasswordEncoder passwordEncoder;
    private final ActorTokenService actorTokenService;

    public EvalActorService(
            @Value("${app.eval.enabled:false}") boolean evalEnabled,
            UserRepository userRepository,
            RestaurantRepository restaurantRepository,
            RiderProfileRepository riderProfileRepository,
            RiderLocationRepository riderLocationRepository,
            RiderLocationStore riderLocationStore,
            PasswordEncoder passwordEncoder,
            ActorTokenService actorTokenService) {
        this.evalEnabled = evalEnabled;
        this.userRepository = userRepository;
        this.restaurantRepository = restaurantRepository;
        this.riderProfileRepository = riderProfileRepository;
        this.riderLocationRepository = riderLocationRepository;
        this.riderLocationStore = riderLocationStore;
        this.passwordEncoder = passwordEncoder;
        this.actorTokenService = actorTokenService;
    }

    @Transactional
    public EvalActorsResponse createActors(EvalActorsRequest request) {
        if (!evalEnabled) {
            throw new ApiException(ErrorCode.EVAL_DISABLED);
        }

        BigDecimal latitude = request.near().lat().setScale(6, RoundingMode.HALF_UP);
        BigDecimal longitude = request.near().lng().setScale(6, RoundingMode.HALF_UP);
        String passwordHash = passwordEncoder.encode(UUID.randomUUID().toString());

        List<EvalActorsResponse.ActorToken> customers = createCustomers(
                request.customers(), passwordHash);
        List<EvalActorsResponse.ActorToken> restaurants = createRestaurants(
                request.restaurants(), passwordHash, latitude, longitude);
        List<EvalActorsResponse.RiderActor> riders = createRiders(
                request.riders(), request.riderCapacity(), passwordHash, latitude, longitude);

        return new EvalActorsResponse(riders, restaurants, customers);
    }

    private List<EvalActorsResponse.ActorToken> createCustomers(int count, String passwordHash) {
        List<User> users = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            users.add(newUser(Role.CUSTOMER, passwordHash));
        }
        userRepository.saveAll(users);

        List<EvalActorsResponse.ActorToken> actors = new ArrayList<>(count);
        for (User user : users) {
            actors.add(new EvalActorsResponse.ActorToken(
                    user.getId().toString(), actorTokenService.issueForUser(user.getId())));
        }
        return actors;
    }

    private List<EvalActorsResponse.ActorToken> createRestaurants(
            int count, String passwordHash, BigDecimal latitude, BigDecimal longitude) {
        List<User> owners = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            owners.add(newUser(Role.RESTAURANT, passwordHash));
        }
        userRepository.saveAll(owners);

        List<Restaurant> restaurants = new ArrayList<>(count);
        for (User owner : owners) {
            UUID id = UUID.randomUUID();
            restaurants.add(new Restaurant(
                    id,
                    owner,
                    "Eval Restaurant " + id,
                    "Near " + latitude.toPlainString() + ", " + longitude.toPlainString(),
                    latitude,
                    longitude,
                    true
            ));
        }
        restaurantRepository.saveAll(restaurants);

        List<EvalActorsResponse.ActorToken> actors = new ArrayList<>(count);
        for (int i = 0; i < restaurants.size(); i++) {
            actors.add(new EvalActorsResponse.ActorToken(
                    restaurants.get(i).getId().toString(),
                    actorTokenService.issueForUser(owners.get(i).getId())));
        }
        return actors;
    }

    private List<EvalActorsResponse.RiderActor> createRiders(
            int count, int capacity, String passwordHash, BigDecimal latitude, BigDecimal longitude) {
        List<User> users = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            users.add(newUser(Role.RIDER, passwordHash));
        }
        userRepository.saveAll(users);

        List<RiderProfile> profiles = new ArrayList<>(count);
        List<RiderLocation> locations = new ArrayList<>(count);
        Instant now = Instant.now();
        for (User user : users) {
            profiles.add(new RiderProfile(user.getId(), capacity));
            locations.add(new RiderLocation(user.getId(), latitude, longitude, now));
        }
        riderProfileRepository.saveAll(profiles);
        riderLocationRepository.saveAll(locations);
        for (RiderLocation location : locations) {
            riderLocationStore.update(location.getUserId(), location.getLatitude(),
                    location.getLongitude(), now);
        }

        List<EvalActorsResponse.RiderActor> actors = new ArrayList<>(count);
        for (User user : users) {
            actors.add(new EvalActorsResponse.RiderActor(
                    user.getId().toString(), actorTokenService.issueForUser(user.getId()), capacity));
        }
        return actors;
    }

    private User newUser(Role role, String passwordHash) {
        UUID id = UUID.randomUUID();
        String label = role.name().toLowerCase(Locale.ROOT);
        return new User(
                id,
                "Eval " + role.name() + " " + id,
                "eval-" + label + "-" + id + "@example.com",
                passwordHash,
                role
        );
    }
}

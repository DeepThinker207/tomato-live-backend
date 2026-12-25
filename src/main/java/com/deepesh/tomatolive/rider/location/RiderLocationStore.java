package com.deepesh.tomatolive.rider.location;

import com.deepesh.tomatolive.rider.config.RiderLocationProperties;
import org.springframework.data.geo.Circle;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.Metrics;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.GeoOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class RiderLocationStore {

    private final StringRedisTemplate redisTemplate;
    private final RiderLocationProperties properties;
    private final ObjectMapper objectMapper;

    public RiderLocationStore(StringRedisTemplate redisTemplate,
                              RiderLocationProperties properties,
                              ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public void update(UUID riderId, BigDecimal latitude, BigDecimal longitude, Instant recordedAt) {
        String id = riderId.toString();
        GeoOperations<String, String> geo = redisTemplate.opsForGeo();
        geo.add(properties.geoKey(),
                new Point(longitude.doubleValue(), latitude.doubleValue()), id);
        redisTemplate.opsForValue().set(lastSeenKey(riderId), Long.toString(recordedAt.getEpochSecond()));

        String payload = objectMapper.writeValueAsString(
                new RiderLocationSnapshot(id, latitude, longitude, recordedAt));
        redisTemplate.opsForValue().set(snapshotKey(riderId), payload);
        redisTemplate.convertAndSend(channel(riderId), payload);
    }

    public boolean isOnline(UUID riderId, Instant now) {
        String value = redisTemplate.opsForValue().get(lastSeenKey(riderId));
        if (value == null) {
            return false;
        }
        try {
            long lastSeen = Long.parseLong(value);
            return lastSeen > now.minusSeconds(properties.offlineSeconds()).getEpochSecond();
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    public Optional<RiderLocationSnapshot> findLatest(UUID riderId) {
        String payload = redisTemplate.opsForValue().get(snapshotKey(riderId));
        if (payload == null || payload.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(objectMapper.readValue(payload, RiderLocationSnapshot.class));
    }

    public List<UUID> findNearby(double latitude, double longitude, double radiusKm) {
        Circle circle = new Circle(new Point(longitude, latitude),
                new Distance(radiusKm, Metrics.KILOMETERS));
        return redisTemplate.opsForGeo()
                .radius(properties.geoKey(), circle, RedisGeoCommands.GeoRadiusCommandArgs.newGeoRadiusArgs().sortAscending())
                .getContent()
                .stream()
                .map(result -> UUID.fromString(result.getContent().getName()))
                .toList();
    }

    public void remove(UUID riderId) {
        redisTemplate.opsForGeo().remove(properties.geoKey(), riderId.toString());
        redisTemplate.delete(List.of(lastSeenKey(riderId), snapshotKey(riderId)));
    }

    public String geoKey() {
        return properties.geoKey();
    }

    private String lastSeenKey(UUID riderId) {
        return properties.lastSeenKeyPrefix() + riderId;
    }

    private String snapshotKey(UUID riderId) {
        return properties.snapshotKeyPrefix() + riderId;
    }

    private String channel(UUID riderId) {
        return properties.channelPrefix() + riderId;
    }
}

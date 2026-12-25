package com.deepesh.tomatolive.rider.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.rider.location")
public record RiderLocationProperties(
        String geoKey,
        String lastSeenKeyPrefix,
        String snapshotKeyPrefix,
        String channelPrefix,
        long offlineSeconds
) {
    public RiderLocationProperties {
        if (geoKey == null || geoKey.isBlank()) {
            geoKey = "tomato:riders:geo:default";
        }
        if (lastSeenKeyPrefix == null || lastSeenKeyPrefix.isBlank()) {
            lastSeenKeyPrefix = "tomato:riders:last_seen:";
        }
        if (snapshotKeyPrefix == null || snapshotKeyPrefix.isBlank()) {
            snapshotKeyPrefix = "tomato:riders:location:";
        }
        if (channelPrefix == null || channelPrefix.isBlank()) {
            channelPrefix = "tomato:riders:location:channel:";
        }
        if (offlineSeconds <= 0) {
            offlineSeconds = 60;
        }
    }
}

package com.deepesh.tomatolive.security.config;

import java.security.GeneralSecurityException;
import java.time.Instant;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtConfigTest {

    @Test
    void acceptsOurTokenAndRejectsOneSignedWithAnotherKey()
            throws GeneralSecurityException {
        JwtConfig config = new JwtConfig();
        KeyGenerator generator = KeyGenerator.getInstance("HmacSHA256");
        generator.init(256);
        SecretKey appKey = generator.generateKey();
        SecretKey otherKey = generator.generateKey();

        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("tomato-live")
                .subject("test-customer")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(300))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        JwtEncoderParameters params = JwtEncoderParameters.from(header, claims);

        JwtDecoder decoder = config.jwtDecoder(appKey, "tomato-live");
        String validToken = config.jwtEncoder(appKey).encode(params).getTokenValue();
        String otherToken = config.jwtEncoder(otherKey).encode(params).getTokenValue();

        assertEquals("test-customer", decoder.decode(validToken).getSubject());
        assertThrows(JwtException.class, () -> decoder.decode(otherToken));
    }
}
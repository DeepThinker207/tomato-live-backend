package com.deepesh.tomatolive.security;

import com.deepesh.tomatolive.support.PostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitsIntegrationTest extends PostgresIntegrationTest {
    @Autowired StringRedisTemplate redis;
    @Autowired ObjectMapper mapper;

    private MockHttpServletRequest actor() {
        var request = new MockHttpServletRequest("POST", "/api/support/ask");
        var token = Jwt.withTokenValue("test").header("alg", "HS256")
                .subject(UUID.randomUUID().toString()).build();
        request.setUserPrincipal(new JwtAuthenticationToken(token));
        return request;
    }

    @Test
    void quotasArePerActorAndRecoverAfterRedisExpiry() throws Exception {
        var limiter = new RateLimits(redis, mapper, 1, 1, 1, 1, 1).bucket("test", "POST", 1);
        var first = actor();
        assertThat(limiter.preHandle(first, new MockHttpServletResponse(), this)).isTrue();
        var rejected = new MockHttpServletResponse();
        assertThat(limiter.preHandle(first, rejected, this)).isFalse();
        assertThat(rejected.getStatus()).isEqualTo(429);
        assertThat(rejected.getHeader("Retry-After")).isEqualTo("1");
        assertThat(rejected.getContentAsString()).contains("RATE_LIMITED");
        assertThat(limiter.preHandle(actor(), new MockHttpServletResponse(), this)).isTrue();
        Thread.sleep(1100);
        assertThat(limiter.preHandle(first, new MockHttpServletResponse(), this)).isTrue();
    }
}

package com.deepesh.tomatolive.security;

import com.deepesh.tomatolive.common.response.ApiErrorResponse;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.time.Instant;
import java.util.List;

@Component
public class RateLimits implements WebMvcConfigurer {
    private static final DefaultRedisScript<Long> WINDOW = new DefaultRedisScript<>("""
            local count = redis.call('INCR', KEYS[1])
            if count == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]) end
            if count > tonumber(ARGV[2]) then return math.max(1, redis.call('TTL', KEYS[1])) end
            return 0
            """, Long.class);

    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;
    private final int seconds;
    private final int support;
    private final int create;
    private final int tracking;
    private final int eval;

    public RateLimits(StringRedisTemplate redis, ObjectMapper mapper,
                      @Value("${RATE_WINDOW_SECONDS:60}") int seconds,
                      @Value("${RATE_SUPPORT:30}") int support,
                      @Value("${RATE_ORDERS:300}") int create,
                      @Value("${RATE_TRACK:60}") int tracking,
                      @Value("${RATE_EVAL:120}") int eval) {
        if (seconds < 1) throw new IllegalArgumentException("Invalid rate window");
        this.redis = redis;
        this.mapper = mapper;
        this.seconds = seconds;
        this.support = support;
        this.create = create;
        this.tracking = tracking;
        this.eval = eval;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(bucket("support", "POST", support)).addPathPatterns("/api/support/ask");
        registry.addInterceptor(bucket("orders", "POST", create)).addPathPatterns("/api/orders");
        registry.addInterceptor(bucket("track", "GET", tracking)).addPathPatterns("/api/orders/*/track");
        registry.addInterceptor(bucket("eval", "POST", eval)).addPathPatterns("/api/eval/actors");
    }

    HandlerInterceptor bucket(String name, String method, int limit) {
        return new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response,
                                     Object handler) throws IOException {
                if (limit <= 0 || request.getDispatcherType() != DispatcherType.REQUEST
                        || !method.equals(request.getMethod())) return true;
                String identity = "ip:" + request.getRemoteAddr();
                if (request.getUserPrincipal() instanceof Authentication auth) {
                    if (auth.getPrincipal() instanceof Jwt jwt) identity = "user:" + jwt.getSubject();
                    if (auth.getPrincipal() instanceof ActorUserDetails user) identity = "user:" + user.getUserId();
                }
                Long retry;
                try {
                    retry = redis.execute(WINDOW, List.of("tomato:rate:" + name + ":" + identity),
                            Integer.toString(seconds), Integer.toString(limit));
                } catch (DataAccessException unavailable) {
                    // Keep otherwise healthy endpoints available when Redis is down.
                    return true;
                }
                if (retry == null || retry == 0) return true;
                response.setStatus(429);
                response.setHeader("Retry-After", retry.toString());
                response.setContentType("application/json");
                mapper.writeValue(response.getOutputStream(), new ApiErrorResponse(Instant.now(), 429,
                        "Too Many Requests", "RATE_LIMITED", "Try again later.", request.getRequestURI(), List.of()));
                return false;
            }
        };
    }
}

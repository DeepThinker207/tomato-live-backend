package com.deepesh.tomatolive.security.config;

import com.deepesh.tomatolive.common.response.ApiErrorResponse;
import org.springframework.security.web.AuthenticationEntryPoint;
import tools.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.http.HttpMethod;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final boolean evalEnabled;

    public SecurityConfig(@Value("${app.eval.enabled:false}") boolean evalEnabled) {
        this.evalEnabled = evalEnabled;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, ObjectMapper mapper) throws Exception {
        AuthenticationEntryPoint unauthorized = (request, response, cause) -> {
            response.setStatus(401);
            response.setHeader("WWW-Authenticate", "Bearer");
            response.setContentType("application/json");
            mapper.writeValue(response.getOutputStream(), new ApiErrorResponse(Instant.now(), 401,
                    "Unauthorized", "UNAUTHORIZED", "Authentication is required.", request.getRequestURI(), List.of()));
        };
        http
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .exceptionHandling(errors -> errors.authenticationEntryPoint(unauthorized))
                .httpBasic(basic -> basic.authenticationEntryPoint(unauthorized))
                .oauth2ResourceServer(oauth2 -> oauth2.authenticationEntryPoint(unauthorized).jwt(Customizer.withDefaults()))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> {
                    authorize.requestMatchers(
                            HttpMethod.GET,
                            "/",
                            "/actuator/health", "/docs", "/swagger-ui/**", "/v3/api-docs/**"
                    ).permitAll();
                    authorize.requestMatchers(HttpMethod.HEAD, "/actuator/health").permitAll();
                    authorize.requestMatchers(HttpMethod.POST, "/api/payments/webhook").permitAll();
                    if (evalEnabled) {
                        authorize.requestMatchers(HttpMethod.POST, "/api/eval/actors").permitAll();
                    }
                    authorize.anyRequest().authenticated();
                });
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}

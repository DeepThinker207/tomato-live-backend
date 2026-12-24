package com.deepesh.tomatolive.security;

import com.deepesh.tomatolive.common.exception.ApiException;
import com.deepesh.tomatolive.common.exception.ErrorCode;
import com.deepesh.tomatolive.user.repository.UserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class AuthenticatedActorResolver {

    private final UserRepository userRepository;

    public AuthenticatedActorResolver(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public AuthenticatedActor resolve() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            throw new ApiException(ErrorCode.UNAUTHORIZED);
        }

        if (auth.getPrincipal() instanceof ActorUserDetails user) {
            return new AuthenticatedActor(user.getUserId(), user.getRole());
        }

        if (auth.getPrincipal() instanceof Jwt jwt) {
            UUID userId = parseUserId(jwt.getSubject());
            return userRepository.findById(userId)
                    .map(user -> new AuthenticatedActor(user.getId(), user.getRole()))
                    .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
        }

        throw new ApiException(ErrorCode.UNAUTHORIZED);
    }

    private UUID parseUserId(String subject) {
        if (subject == null) {
            throw new ApiException(ErrorCode.UNAUTHORIZED);
        }
        try {
            return UUID.fromString(subject);
        } catch (IllegalArgumentException ex) {
            throw new ApiException(ErrorCode.UNAUTHORIZED);
        }
    }
}
package com.deepesh.tomatolive.security;

import com.deepesh.tomatolive.common.exception.ApiException;
import com.deepesh.tomatolive.common.exception.ErrorCode;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class AuthenticatedActorResolver {

    public AuthenticatedActor resolve() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof ActorUserDetails userDetails)) {
            throw new ApiException(ErrorCode.UNAUTHORIZED);
        }
        return new AuthenticatedActor(userDetails.getUserId(), userDetails.getRole());
    }
}

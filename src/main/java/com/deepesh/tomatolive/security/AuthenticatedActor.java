package com.deepesh.tomatolive.security;

import com.deepesh.tomatolive.common.enums.Role;

import java.util.UUID;

public record AuthenticatedActor(UUID userId, Role role) {
}

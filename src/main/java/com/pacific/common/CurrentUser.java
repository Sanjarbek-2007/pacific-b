package com.pacific.common;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.UUID;

/**
 * Helper to access the current authenticated user's UUID inside services.
 * The JWT filter places the user UUID (as string) as Authentication.principal.name.
 */
public final class CurrentUser {
    private CurrentUser() {}

    public static UUID id() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getName())) {
            throw ApiException.unauthorized("Not authenticated");
        }
        return UUID.fromString(auth.getName());
    }

    public static UUID idOrNull() {
        try { return id(); } catch (Exception e) { return null; }
    }
}

package com.gsbms.security;

import com.gsbms.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** Convenience accessors for the authenticated principal. */
public final class CurrentUser {

    private CurrentUser() {
    }

    public static AppUserDetails require() {
        AppUserDetails principal = getOrNull();
        if (principal == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED",
                    "Authentication is required to access this resource.");
        }
        return principal;
    }

    public static AppUserDetails getOrNull() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }
        if (authentication.getPrincipal() instanceof AppUserDetails principal) {
            return principal;
        }
        return null;
    }
}
package com.agrilink.security;

import com.agrilink.enums.RoleType;
import com.agrilink.exception.UnauthorizedException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** Ownership checks for the signed-in user. */
public final class Access {

    private Access() {
    }

    public static CustomUserDetails current() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof CustomUserDetails details) {
            return details;
        }
        throw new UnauthorizedException("User is not authenticated");
    }

    public static String currentId() {
        return current().getId();
    }

    public static RoleType currentRole() {
        return current().getUser().getRole();
    }

    public static boolean isAdmin() {
        RoleType role = currentRole();
        return role == RoleType.ADMIN || role == RoleType.SUPER_ADMIN;
    }

    /** Lets the owner of a record, or an admin, through. */
    public static void requireOwner(String ownerId) {
        if (!isAdmin() && !currentId().equals(ownerId)) {
            throw denied();
        }
    }

    public static AccessDeniedException denied() {
        return new AccessDeniedException("You do not have access to this record");
    }
}

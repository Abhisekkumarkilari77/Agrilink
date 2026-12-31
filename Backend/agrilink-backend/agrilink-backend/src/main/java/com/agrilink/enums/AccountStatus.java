package com.agrilink.enums;

public enum AccountStatus {
    ACTIVE,
    PENDING,
    APPROVED,
    SUSPENDED,
    REJECTED;

    /** Blocked accounts cannot sign in or use a token they already hold. */
    public boolean isBlocked() {
        return this == SUSPENDED || this == REJECTED;
    }
}

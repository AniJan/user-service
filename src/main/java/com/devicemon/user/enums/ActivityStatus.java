package com.devicemon.user.enums;

public enum ActivityStatus {
    /** Can sign in. */
    ACTIVE,
    /** Temporarily blocked by an admin (Keycloak account disabled, sessions revoked). */
    SUSPENDED,
    /** Left the company / offboarded. Kept for audit, never deleted. */
    INACTIVE
}

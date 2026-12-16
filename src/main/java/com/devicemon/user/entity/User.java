package com.devicemon.user.entity;

import com.devicemon.events.UserRole;
import com.devicemon.user.enums.ActivityStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.Persistable;

/**
 * User profile. {@code id} is the Keycloak user id (= JWT {@code sub}), so a token maps to a
 * profile without any lookup table. Credentials never live here: Keycloak owns them.
 */
@Entity
@Table(name = "app_user")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
public class User implements Persistable<UUID> {

    @Id
    private UUID id;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(nullable = false, unique = true, updatable = false, length = 320)
    private String email;

    /** Last interactive sign-in (from the token's auth_time claim). */
    private Instant loginTime;

    @Column(length = 200)
    private String jobTitle;

    @Column(length = 200)
    private String companyName;

    @Column(nullable = false, length = 3)
    @JdbcTypeCode(SqlTypes.CHAR) // column is CHAR(3) (ISO 4217); without this, schema validation expects VARCHAR
    private String currencyCode;

    @Column(nullable = false, length = 100)
    private String currencyName;

    /** BCP 47 language tag, e.g. "en", "hy-AM". */
    @Column(nullable = false, length = 16)
    private String language;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ActivityStatus activityStatus;

    /** Mirror of the Keycloak realm role (Keycloak + the token remain the authority). */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private UserRole role;

    /**
     * Customer organization, required for CUSTOMER users and null for everyone else (DB check
     * constraint). Mirrored into the Keycloak attribute {@code customer_org_id} so it is in the token.
     */
    private UUID customerOrgId;

    @Column(length = 16)
    private String phoneNumber;

    @Version
    private Long version;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @Transient
    @Getter(AccessLevel.NONE)
    private boolean isNew = true;

    public static User create(UUID keycloakId, String email, UserRole role, UUID customerOrgId, Profile profile) {
        requireConsistent(role, customerOrgId);
        User u = new User();
        u.id = keycloakId;
        u.email = email.toLowerCase();
        u.role = role;
        u.customerOrgId = customerOrgId;
        u.activityStatus = ActivityStatus.ACTIVE;
        u.createdAt = Instant.now();
        u.apply(profile);
        return u;
    }

    public void apply(Profile p) {
        this.name = p.name();
        this.jobTitle = p.jobTitle();
        this.companyName = p.companyName();
        this.currencyCode = p.currencyCode();
        this.currencyName = p.currencyName();
        this.language = p.language();
        this.phoneNumber = p.phoneNumber();
        this.updatedAt = Instant.now();
    }

    /** Role and organization change together: a CUSTOMER must have one, nobody else may. */
    public boolean changeRole(UserRole newRole, UUID newCustomerOrgId) {
        requireConsistent(newRole, newCustomerOrgId);
        if (role == newRole && Objects.equals(customerOrgId, newCustomerOrgId)) {
            return false;
        }
        role = newRole;
        customerOrgId = newCustomerOrgId;
        updatedAt = Instant.now();
        return true;
    }

    private static void requireConsistent(UserRole role, UUID customerOrgId) {
        if ((role == UserRole.CUSTOMER) != (customerOrgId != null)) {
            throw new IllegalArgumentException("customerOrgId is required for CUSTOMER users and forbidden otherwise");
        }
    }

    public boolean changeStatus(ActivityStatus newStatus) {
        if (activityStatus == newStatus) {
            return false;
        }
        activityStatus = newStatus;
        updatedAt = Instant.now();
        return true;
    }

    /** Monotonic: an older token presented later must not move the login time backwards. */
    public boolean recordLogin(Instant authenticatedAt) {
        if (authenticatedAt == null || (loginTime != null && !authenticatedAt.isAfter(loginTime))) {
            return false;
        }
        loginTime = authenticatedAt;
        return true;
    }

    @PostLoad
    @PostPersist
    void markNotNew() {
        this.isNew = false;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    /** Editable profile data (everything except identity, role and status). */
    public record Profile(String name, String jobTitle, String companyName, String currencyCode,
                          String currencyName, String language, String phoneNumber) {
    }

    public long getVersion() { return version == null ? 0 : version; }
}

package com.devicemon.user.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * A customer company. Devices belong to an organization (device.customer_org_id), and every
 * CUSTOMER user is a member of exactly one organization, so colleagues share the same devices.
 */
@Entity
@Table(name = "customer_organization")
@NoArgsConstructor(access = AccessLevel.PROTECTED) // JPA
@Getter
public class Organization {

    public enum Status { ACTIVE, INACTIVE }

    @Id
    private UUID id;

    @Column(nullable = false, length = 200)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Status status;

    @Version
    private Long version;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    public static Organization create(String name) {
        Organization o = new Organization();
        o.id = UUID.randomUUID();
        o.name = name.trim();
        o.status = Status.ACTIVE;
        o.createdAt = Instant.now();
        o.updatedAt = o.createdAt;
        return o;
    }

    public boolean rename(String newName) {
        if (name.equals(newName.trim())) {
            return false;
        }
        name = newName.trim();
        updatedAt = Instant.now();
        return true;
    }

    public boolean changeStatus(Status newStatus) {
        if (status == newStatus) {
            return false;
        }
        status = newStatus;
        updatedAt = Instant.now();
        return true;
    }

    public boolean isActive() {
        return status == Status.ACTIVE;
    }

    public long getVersion() { return version == null ? 0 : version; }
}

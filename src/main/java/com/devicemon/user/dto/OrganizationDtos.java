package com.devicemon.user.dto;

import com.devicemon.user.entity.Organization;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class OrganizationDtos {

    private OrganizationDtos() {
    }

    public record OrganizationRequest(@NotBlank @Size(max = 200) String name) {
    }

    public record OrganizationStatusRequest(@NotNull Organization.Status status) {
    }

    public record OrganizationResponse(UUID id, String name, Organization.Status status, long version,
                                       Instant createdAt, Instant updatedAt) {
        public static OrganizationResponse from(Organization o) {
            return new OrganizationResponse(o.getId(), o.getName(), o.getStatus(), o.getVersion(), o.getCreatedAt(),
                    o.getUpdatedAt());
        }
    }
}

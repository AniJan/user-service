package com.devicemon.user.controller;

import com.devicemon.common.security.CurrentUser;
import com.devicemon.user.dto.OrganizationDtos.OrganizationRequest;
import com.devicemon.user.dto.OrganizationDtos.OrganizationResponse;
import com.devicemon.user.dto.OrganizationDtos.OrganizationStatusRequest;
import com.devicemon.user.dto.UserDtos.UserResponse;
import com.devicemon.user.entity.Organization;
import com.devicemon.user.service.OrganizationService;
import com.devicemon.user.service.UserService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Customer organizations. Managed by ADMIN; CUSTOMER users can read their own and see colleagues. */
@RestController
@RequestMapping("/api/v1/organizations")
@RequiredArgsConstructor
public class OrganizationController {

    private final OrganizationService organizations;
    private final UserService users;

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<OrganizationResponse> create(@Valid @RequestBody OrganizationRequest req) {
        Organization org = organizations.create(req.name());
        return ResponseEntity.created(URI.create("/api/v1/organizations/" + org.getId()))
                .body(OrganizationResponse.from(org));
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public Page<OrganizationResponse> search(@RequestParam(required = false) Organization.Status status,
                                             @RequestParam(required = false) String q,
                                             @PageableDefault(size = 50) Pageable pageable) {
        return organizations.search(status, q, pageable).map(OrganizationResponse::from);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','CUSTOMER')")
    public OrganizationResponse get(CurrentUser user, @PathVariable UUID id) {
        return OrganizationResponse.from(organizations.get(user, id));
    }

    @GetMapping("/{id}/users")
    @PreAuthorize("hasAnyRole('ADMIN','CUSTOMER')")
    public Page<UserResponse> members(CurrentUser user, @PathVariable UUID id,
                                      @PageableDefault(size = 50) Pageable pageable) {
        return users.members(user, id, pageable).map(UserResponse::from);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public OrganizationResponse rename(@PathVariable UUID id, @Valid @RequestBody OrganizationRequest req) {
        return OrganizationResponse.from(organizations.rename(id, req.name()));
    }

    @PutMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public OrganizationResponse changeStatus(@PathVariable UUID id, @Valid @RequestBody OrganizationStatusRequest req) {
        return OrganizationResponse.from(organizations.changeStatus(id, req.status()));
    }
}

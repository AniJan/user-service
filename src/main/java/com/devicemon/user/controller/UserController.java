package com.devicemon.user.controller;

import com.devicemon.common.security.CurrentUser;
import com.devicemon.events.UserRole;
import com.devicemon.user.dto.UserDtos.ChangeRoleRequest;
import com.devicemon.user.dto.UserDtos.ChangeStatusRequest;
import com.devicemon.user.dto.UserDtos.CreateUserRequest;
import com.devicemon.user.dto.UserDtos.UpdateProfileRequest;
import com.devicemon.user.dto.UserDtos.UserResponse;
import com.devicemon.user.enums.ActivityStatus;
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

/**
 * Access matrix:
 * <pre>
 *                          ADMIN        any user (self)        CUSTOMER colleague
 *  create / list users       ✓               –                       –
 *  read profile             any             own              same organization
 *  edit profile             any             own                      –
 *  change role+org / status  ✓ (not own)     –                       –
 * </pre>
 */
@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService service;

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserResponse> create(@Valid @RequestBody CreateUserRequest req) {
        var user = service.create(req.email(), req.initialPassword(), req.role(), req.customerOrgId(),
                req.profile());
        return ResponseEntity.created(URI.create("/api/v1/users/" + user.getId())).body(UserResponse.from(user));
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public Page<UserResponse> search(@RequestParam(required = false) UserRole role,
                                     @RequestParam(required = false) UUID customerOrgId,
                                     @RequestParam(required = false) ActivityStatus status,
                                     @RequestParam(required = false) String q,
                                     @PageableDefault(size = 50) Pageable pageable) {
        return service.search(role, customerOrgId, status, q, pageable).map(UserResponse::from);
    }

    /** Called by the UI right after sign-in: returns the profile and records loginTime. */
    @GetMapping("/me")
    @PreAuthorize("hasAnyRole('ADMIN','CUSTOMER','TECHNICIAN')")
    public UserResponse me(CurrentUser user) {
        return UserResponse.from(service.me(user));
    }

    @PutMapping("/me")
    @PreAuthorize("hasAnyRole('ADMIN','CUSTOMER','TECHNICIAN')")
    public UserResponse updateMe(CurrentUser user, @Valid @RequestBody UpdateProfileRequest req) {
        return UserResponse.from(service.updateProfile(user, user.id(), req.profile()));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','CUSTOMER','TECHNICIAN')")
    public UserResponse get(CurrentUser user, @PathVariable UUID id) {
        return UserResponse.from(service.get(user, id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','CUSTOMER','TECHNICIAN')")
    public UserResponse update(CurrentUser user, @PathVariable UUID id, @Valid @RequestBody UpdateProfileRequest req) {
        return UserResponse.from(service.updateProfile(user, id, req.profile()));
    }

    @PutMapping("/{id}/role")
    @PreAuthorize("hasRole('ADMIN')")
    public UserResponse changeRole(CurrentUser user, @PathVariable UUID id, @Valid @RequestBody ChangeRoleRequest req) {
        return UserResponse.from(service.changeRole(user, id, req.role(), req.customerOrgId()));
    }

    @PutMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public UserResponse changeStatus(CurrentUser user, @PathVariable UUID id,
                                     @Valid @RequestBody ChangeStatusRequest req) {
        return UserResponse.from(service.changeStatus(user, id, req.activityStatus()));
    }
}

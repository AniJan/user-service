package com.devicemon.user.service;

import com.devicemon.common.outbox.OutboxWriter;
import com.devicemon.common.security.CurrentUser;
import com.devicemon.common.web.BusinessRuleException;
import com.devicemon.common.web.NotFoundException;
import com.devicemon.events.Topics;
import com.devicemon.events.UserRole;
import com.devicemon.events.UserSnapshotEvent;
import com.devicemon.user.client.KeycloakAdminClient;
import com.devicemon.user.dto.ProfileCommand;
import com.devicemon.user.enums.ActivityStatus;
import com.devicemon.user.entity.Organization;
import com.devicemon.user.entity.User;
import com.devicemon.user.repository.OrganizationRepository;
import com.devicemon.user.repository.UserRepository;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Two systems hold user state: Keycloak (identity, credentials, role, organization claim) and our
 * DB (profile).
 * Keycloak first (it can reject: duplicate email), then the local DB; if the local step fails,
 * the Keycloak change is compensated.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class UserService {

    private final UserRepository repository;
    private final OrganizationRepository organizations;
    private final KeycloakAdminClient keycloak;
    private final CurrencyCatalog currencies;
    private final OutboxWriter outbox;
    private final TransactionTemplate tx;

    /** Not @Transactional on purpose: the remote call must not hold a DB transaction open. */
    public User create(String email, String initialPassword, UserRole role, UUID customerOrgId,
                       ProfileCommand profile) {
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        if (repository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new BusinessRuleException("email-taken", "A user with email " + normalizedEmail + " already exists");
        }
        Organization org = requireOrganizationFor(role, customerOrgId);
        User.Profile validated = toProfile(profile, org);
        UUID keycloakId = keycloak.createUser(normalizedEmail, validated.name(), initialPassword, role, customerOrgId);
        try {
            return tx.execute(status -> {
                User user = repository.saveAndFlush(
                        User.create(keycloakId, normalizedEmail, role, customerOrgId, validated));
                publish(user);
                return user;
            });
        } catch (RuntimeException e) {
            log.warn("Local user creation failed, removing Keycloak user {}", keycloakId, e);
            keycloak.deleteUser(keycloakId);
            throw e;
        }
    }

    /**
     * Profile of the caller. Also records the login time from the token's auth_time: clients call
     * /me right after sign-in. (Production alternative: a Keycloak event-listener SPI publishing
     * LOGIN events to Kafka, which also captures logins that never reach this API.)
     */
    @Transactional
    public User me(CurrentUser caller) {
        User user = load(caller.id());
        user.recordLogin(caller.authenticatedAt());
        return user;
    }

    @Transactional(readOnly = true)
    public User get(CurrentUser caller, UUID id) {
        User user = load(id);
        boolean colleague = user.getCustomerOrgId() != null && caller.belongsTo(user.getCustomerOrgId());
        if (!caller.isAdmin() && !caller.id().equals(id) && !colleague) {
            throw new NotFoundException("User", id);
        }
        return user;
    }

    @Transactional(readOnly = true)
    public Page<User> search(UserRole role, UUID customerOrgId, ActivityStatus status, String query,
                             Pageable pageable) {
        return repository.search(role, customerOrgId, status,
                query == null || query.isBlank() ? null : query.trim(), pageable);
    }

    /** Members of an organization: for ADMIN, and for CUSTOMER users of that organization. */
    @Transactional(readOnly = true)
    public Page<User> members(CurrentUser caller, UUID organizationId, Pageable pageable) {
        if (!caller.isAdmin() && !caller.belongsTo(organizationId)) {
            throw new NotFoundException("Organization", organizationId);
        }
        return repository.search(UserRole.CUSTOMER, organizationId, null, null, pageable);
    }

    @Transactional
    public User updateProfile(CurrentUser caller, UUID id, ProfileCommand profile) {
        if (!caller.isAdmin() && !caller.id().equals(id)) {
            throw new AccessDeniedException("Users can only edit their own profile");
        }
        User user = load(id);
        Organization org = user.getCustomerOrgId() == null ? null
                : organizations.findById(user.getCustomerOrgId()).orElse(null);
        String oldName = user.getName();
        user.apply(toProfile(profile, org));
        repository.flush();
        if (!oldName.equals(user.getName())) {
            keycloak.updateName(id, user.getName());
        }
        publish(user);
        return user;
    }

    /** Role and organization change together (a CUSTOMER must belong to an organization). */
    @Transactional
    public User changeRole(CurrentUser caller, UUID id, UserRole newRole, UUID customerOrgId) {
        if (caller.id().equals(id)) {
            throw new BusinessRuleException("self-role-change", "Admins cannot change their own role");
        }
        Organization org = requireOrganizationFor(newRole, customerOrgId);
        User user = load(id);
        UserRole oldRole = user.getRole();
        if (user.changeRole(newRole, customerOrgId)) {
            if (org != null) {
                user.apply(withCompany(user, org.getName()));
            }
            repository.flush();
            // If Keycloak fails, the exception rolls the local change back.
            keycloak.changeRoleAndOrganization(id, oldRole, newRole, customerOrgId);
            publish(user);
        }
        return user;
    }

    @Transactional
    public User changeStatus(CurrentUser caller, UUID id, ActivityStatus newStatus) {
        if (caller.id().equals(id)) {
            throw new BusinessRuleException("self-status-change", "Admins cannot change their own status");
        }
        User user = load(id);
        if (user.changeStatus(newStatus)) {
            repository.flush();
            keycloak.setEnabled(id, newStatus == ActivityStatus.ACTIVE);
            publish(user);
        }
        return user;
    }

    private User load(UUID id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("User", id));
    }

    private Organization requireOrganizationFor(UserRole role, UUID customerOrgId) {
        if (role != UserRole.CUSTOMER) {
            if (customerOrgId != null) {
                throw new BusinessRuleException("organization-not-allowed",
                        "Only CUSTOMER users belong to a customer organization");
            }
            return null;
        }
        if (customerOrgId == null) {
            throw new BusinessRuleException("organization-required", "CUSTOMER users need a customerOrgId");
        }
        Organization org = organizations.findById(customerOrgId)
                .orElseThrow(() -> new BusinessRuleException("organization-unknown",
                        "Organization " + customerOrgId + " does not exist"));
        if (!org.isActive()) {
            throw new BusinessRuleException("organization-inactive", "Organization " + org.getName() + " is inactive");
        }
        return org;
    }

    /** For CUSTOMER users the company name is always the organization's name. */
    private User.Profile toProfile(ProfileCommand p, Organization org) {
        String currencyCode = p.currencyCode().toUpperCase(Locale.ROOT);
        String company = org != null ? org.getName() : p.companyName();
        return new User.Profile(p.name().trim(), p.jobTitle(), company, currencyCode,
                currencies.nameOf(currencyCode), p.language(), p.phoneNumber());
    }

    private static User.Profile withCompany(User u, String company) {
        return new User.Profile(u.getName(), u.getJobTitle(), company, u.getCurrencyCode(), u.getCurrencyName(),
                u.getLanguage(), u.getPhoneNumber());
    }

    private void publish(User u) {
        var event = new UserSnapshotEvent(UUID.randomUUID(), u.getId(), u.getVersion(), u.getName(), u.getRole(),
                u.getCustomerOrgId(), u.getActivityStatus().name(), Instant.now());
        outbox.append(Topics.USER_EVENTS, u.getId().toString(), event);
    }
}

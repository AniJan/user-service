package com.devicemon.user.service;

import com.devicemon.common.outbox.OutboxWriter;
import com.devicemon.common.security.CurrentUser;
import com.devicemon.common.web.BusinessRuleException;
import com.devicemon.common.web.NotFoundException;
import com.devicemon.events.OrganizationSnapshotEvent;
import com.devicemon.events.Topics;
import com.devicemon.user.entity.Organization;
import com.devicemon.user.repository.OrganizationRepository;
import com.devicemon.user.repository.UserRepository;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OrganizationService {

    private final OrganizationRepository organizations;
    private final UserRepository users;
    private final OutboxWriter outbox;

    @Transactional
    public Organization create(String name) {
        if (organizations.existsByNameIgnoreCase(name.trim())) {
            throw new BusinessRuleException("organization-name-taken", "Organization " + name + " already exists");
        }
        Organization org = organizations.saveAndFlush(Organization.create(name));
        publish(org);
        return org;
    }

    /** ADMIN sees any organization, a CUSTOMER only his own (404 otherwise). */
    @Transactional(readOnly = true)
    public Organization get(CurrentUser caller, UUID id) {
        if (!caller.isAdmin() && !caller.belongsTo(id)) {
            throw new NotFoundException("Organization", id);
        }
        return load(id);
    }

    @Transactional(readOnly = true)
    public Page<Organization> search(Organization.Status status, String q, Pageable pageable) {
        return organizations.search(status, q == null || q.isBlank() ? null : q.trim(), pageable);
    }

    @Transactional
    public Organization rename(UUID id, String name) {
        Organization org = load(id);
        if (org.rename(name)) {
            organizations.flush();
            users.renameCompany(id, org.getName());
            publish(org);
        }
        return org;
    }

    /**
     * Deactivating an organization blocks new device assignments to it. Its users and devices are
     * NOT changed automatically: suspending users and reassigning devices are deliberate admin
     * actions.
     */
    @Transactional
    public Organization changeStatus(UUID id, Organization.Status status) {
        Organization org = load(id);
        if (org.changeStatus(status)) {
            organizations.flush();
            publish(org);
        }
        return org;
    }

    private Organization load(UUID id) {
        return organizations.findById(id).orElseThrow(() -> new NotFoundException("Organization", id));
    }

    private void publish(Organization o) {
        var event = new OrganizationSnapshotEvent(UUID.randomUUID(), o.getId(), o.getVersion(), o.getName(),
                o.getStatus().name(), Instant.now());
        outbox.append(Topics.ORGANIZATION_EVENTS, o.getId().toString(), event);
    }
}

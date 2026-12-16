package com.devicemon.user.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devicemon.events.UserRole;
import java.time.Instant;
import java.util.UUID;

import com.devicemon.user.enums.ActivityStatus;
import org.junit.jupiter.api.Test;

class UserTest {

    private final UUID acme = UUID.randomUUID();
    private final User user = User.create(UUID.randomUUID(), "Carl@Acme.local", UserRole.CUSTOMER, acme,
            new User.Profile("Carl Customer", "Ops", "Acme", "EUR", "Euro", "en", "+491510000002"));

    @Test
    void emailIsNormalizedAndUserStartsActive() {
        assertThat(user.getEmail()).isEqualTo("carl@acme.local");
        assertThat(user.getActivityStatus()).isEqualTo(ActivityStatus.ACTIVE);
        assertThat(user.getCustomerOrgId()).isEqualTo(acme);
    }

    @Test
    void loginTimeOnlyMovesForward() {
        Instant t1 = Instant.parse("2026-12-15T10:00:00Z");
        assertThat(user.recordLogin(t1)).isTrue();
        assertThat(user.recordLogin(t1.minusSeconds(3600))).as("older token").isFalse();
        assertThat(user.recordLogin(t1)).as("same session").isFalse();
        assertThat(user.getLoginTime()).isEqualTo(t1);
    }

    @Test
    void customerMustBelongToAnOrganizationAndOthersMustNot() {
        var profile = new User.Profile("X", null, null, "USD", "US Dollar", "en", null);
        assertThatThrownBy(() -> User.create(UUID.randomUUID(), "a@b.c", UserRole.CUSTOMER, null, profile))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> User.create(UUID.randomUUID(), "a@b.c", UserRole.TECHNICIAN, acme, profile))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void roleAndOrganizationChangeTogether() {
        assertThat(user.changeRole(UserRole.CUSTOMER, acme)).as("no-op").isFalse();
        UUID globex = UUID.randomUUID();
        assertThat(user.changeRole(UserRole.CUSTOMER, globex)).as("moved to another org").isTrue();
        assertThat(user.changeRole(UserRole.TECHNICIAN, null)).isTrue();
        assertThat(user.getCustomerOrgId()).isNull();
    }
}

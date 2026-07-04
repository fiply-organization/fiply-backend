package com.typer.users.internal.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UserTest {

    @Test
    void provision_setsDefaults() {
        User user = User.provision("kc-sub-123", "jan", "jan@example.com");

        assertThat(user.getId()).isNotNull();
        assertThat(user.getExternalId()).isEqualTo("kc-sub-123");
        assertThat(user.getLogin()).isEqualTo("jan");
        assertThat(user.getEmail()).isEqualTo("jan@example.com");
        assertThat(user.getRole()).isEqualTo(UserGlobalRole.USER);
        assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(user.getPoints()).isZero();
    }

    @Test
    void provision_generatesDistinctIds() {
        User a = User.provision("ext-a", "a", "a@example.com");
        User b = User.provision("ext-b", "b", "b@example.com");

        assertThat(a.getId()).isNotEqualTo(b.getId());
    }
}

package com.fiply.users.internal.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UserTest {

    @Test
    void provision_setsDefaults() {
        User user = User.provision("jan", "jan@example.com", Language.EN);

        assertThat(user.getId()).isNotNull();
        assertThat(user.getLogin()).isEqualTo("jan");
        assertThat(user.getEmail()).isEqualTo("jan@example.com");
        assertThat(user.getRole()).isEqualTo(UserGlobalRole.USER);
        assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(user.getPoints()).isZero();
    }

    @Test
    void provision_generatesDistinctIds() {
        User a = User.provision("a", "a@example.com", Language.EN);
        User b = User.provision("b", "b@example.com", Language.EN);

        assertThat(a.getId()).isNotEqualTo(b.getId());
    }
}

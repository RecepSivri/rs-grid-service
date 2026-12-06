package com.rs.gridservice.dto;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;

class PermissionTest {

    @ParameterizedTest
    @EnumSource(Permission.class)
    void roleNameAndToJsonAreKebabCaseAndRoundTrip(Permission permission) {
        assertThat(permission.roleName()).isEqualTo(permission.toJson());
        assertThat(permission.roleName()).doesNotContain("_");
        assertThat(Permission.fromJson(permission.toJson())).isEqualTo(permission);
        assertThat(Permission.fromRoleNameOrNull(permission.roleName())).isEqualTo(permission);
    }

    @Test
    void toJsonProducesTheExactExpectedRoleNames() {
        assertThat(Permission.PROJECT_MANAGEMENT.toJson()).isEqualTo("project-management");
        assertThat(Permission.TEST_MANAGEMENT.toJson()).isEqualTo("test-management");
    }

    @Test
    void fromJsonIsCaseInsensitiveAndTrims() {
        assertThat(Permission.fromJson(" project-management ")).isEqualTo(Permission.PROJECT_MANAGEMENT);
        assertThat(Permission.fromJson("TEST-MANAGEMENT")).isEqualTo(Permission.TEST_MANAGEMENT);
    }

    @Test
    void fromRoleNameOrNullReturnsNullForUnknownOrUserTypeRoleNames() {
        assertThat(Permission.fromRoleNameOrNull("admin")).isNull();
        assertThat(Permission.fromRoleNameOrNull("desktop")).isNull();
        assertThat(Permission.fromRoleNameOrNull("offline_access")).isNull();
    }
}
